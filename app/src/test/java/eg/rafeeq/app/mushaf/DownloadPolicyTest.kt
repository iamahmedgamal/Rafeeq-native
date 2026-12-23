package eg.rafeeq.app.mushaf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The owner's download rules (2026-12-21): the size is shown before the press,
 * above 20 MB a metered connection needs an explicit second press, and there
 * is no lighter quality to offer.
 */
class DownloadPolicyTest {

    private val twentyMb = 20L * 1024 * 1024

    @Test fun aSmallFileStartsOnAnyConnection() {
        assertEquals(DownloadPolicy.Decision.START, DownloadPolicy.decide(935_074, unmetered = false))
        assertEquals(DownloadPolicy.Decision.START, DownloadPolicy.decide(935_074, unmetered = true))
    }

    @Test fun exactlyTheLimitStillStarts() {
        assertEquals(DownloadPolicy.Decision.START, DownloadPolicy.decide(twentyMb, unmetered = false))
    }

    @Test fun aboveTheLimitOnMobileDataAsksFirst() {
        assertEquals(
            DownloadPolicy.Decision.ASK_MOBILE_DATA,
            DownloadPolicy.decide(twentyMb + 1, unmetered = false)
        )
        // Al-Baqarah, measured live 2026-12-21.
        assertEquals(
            DownloadPolicy.Decision.ASK_MOBILE_DATA,
            DownloadPolicy.decide(191_343_486, unmetered = false)
        )
    }

    @Test fun theSameFileOnWifiJustStarts() {
        assertEquals(
            DownloadPolicy.Decision.START,
            DownloadPolicy.decide(191_343_486, unmetered = true)
        )
    }

    @Test fun anUnknownSizeIsAskedAboutNeverGuessed() {
        assertEquals(
            DownloadPolicy.Decision.ASK_UNKNOWN_SIZE,
            DownloadPolicy.decide(null, unmetered = false)
        )
        assertEquals(
            DownloadPolicy.Decision.ASK_UNKNOWN_SIZE,
            DownloadPolicy.decide(null, unmetered = true)
        )
    }

    @Test fun theSizeReadsWithWesternDigits() {
        assertEquals("182.5 ميجا", DownloadPolicy.formatSize(191_343_486))
        assertEquals("115.1 ميجا", DownloadPolicy.formatSize(120_641_555))
        assertEquals("2 ميجا", DownloadPolicy.formatSize(2L * 1024 * 1024))
        assertEquals("913 كيلوبايت", DownloadPolicy.formatSize(935_074))
        assertEquals("512 بايت", DownloadPolicy.formatSize(512))
        assertEquals("", DownloadPolicy.formatSize(null))
        assertEquals("", DownloadPolicy.formatSize(0))
    }

    @Test fun theSizeNeverCarriesArabicIndicDigits() {
        // The app's rule: Western digits everywhere outside the Quran.
        val text = DownloadPolicy.formatSize(191_343_486)
        listOf('٠', '١', '٢', '٣', '٤', '٥', '٦', '٧', '٨', '٩').forEach { digit ->
            assertEquals(false, text.contains(digit))
        }
    }

    @Test fun contentRangeTotalIsReadFromTheHeader() {
        assertEquals(191_343_486L, ContentRange.parseTotal("bytes 0-0/191343486"))
        assertEquals(935_074L, ContentRange.parseTotal("bytes 0-0/935074"))
        assertNull(ContentRange.parseTotal("bytes 0-0/*"))
        assertNull(ContentRange.parseTotal("bytes 0-0"))
        assertNull(ContentRange.parseTotal(null))
        assertNull(ContentRange.parseTotal(""))
        assertNull(ContentRange.parseTotal("bytes 0-0/0"))
    }

    @Test fun theLedgerRemembersSizesAcrossReads() {
        val store = object : MushafKeyValue {
            val map = mutableMapOf<String, String>()
            override fun get(key: String): String? = map[key]
            override fun set(key: String, value: String) {
                map[key] = value
            }

            override fun remove(key: String) {
                map.remove(key)
            }
        }
        val ledger = SurahSizeLedger(store)
        assertNull(ledger.known("mahmoud-husary/r1", 2))

        ledger.record("mahmoud-husary/r1", 2, 191_343_486)
        ledger.record("mahmoud-husary/r1", 1, 935_074)

        assertEquals(191_343_486L, ledger.known("mahmoud-husary/r1", 2))
        assertEquals(935_074L, ledger.known("mahmoud-husary/r1", 1))
        assertEquals(2, ledger.all().size)
        assertEquals("mahmoud-husary/r1/002", ledger.key("mahmoud-husary/r1", 2))
    }

    @Test fun aBrokenLedgerReadsAsEmptyInsteadOfCrashing() {
        val store = object : MushafKeyValue {
            override fun get(key: String): String = "not json"
            override fun set(key: String, value: String) {}
            override fun remove(key: String) {}
        }
        assertEquals(emptyMap<String, Long>(), SurahSizeLedger(store).all())
    }
}
