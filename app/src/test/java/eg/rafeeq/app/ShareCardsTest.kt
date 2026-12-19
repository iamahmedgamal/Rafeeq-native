package eg.rafeeq.app

import eg.rafeeq.app.share.ShareCards
import org.junit.Assert.*
import org.junit.Test

/** Useful-result share cards: exact words, download link, nothing personal. */
class ShareCardsTest {
    @Test fun prayerCardCarriesTimesPlaceAndLink() {
        val spec = ShareCards.prayer(
            "القاهرة", "الخميس 17 ديسمبر 2026",
            listOf("الفجر" to "05:12 ص", "الشروق" to "06:45 ص", "الظهر" to "11:51 ص",
                "العصر" to "02:39 م", "المغرب" to "04:58 م", "العشاء" to "06:21 م"),
        )
        assertTrue(spec.renderable)
        assertEquals(6, spec.rows.size)
        val text = ShareCards.shareText(spec, withImage = false)
        assertTrue(text.contains("الفجر: 05:12 ص"))
        assertTrue(text.contains("القاهرة"))
        assertTrue(text.endsWith("حمّل رفيق مجانًا: https://rafeeq-eg.pages.dev/"))
    }

    @Test fun emptyResultIsNeverShared() {
        assertFalse(ShareCards.prayer("القاهرة", "", emptyList()).renderable)
        assertFalse(ShareCards.servicePapers("جواز السفر", emptyList()).renderable)
        assertEquals("", ShareCards.shareText(ShareCards.Spec("x", "", rows = emptyList()), withImage = false))
    }

    @Test fun servicePapersAreNumberedAndCapped() {
        val docs = (1..12).map { "ورقة $it" }
        val spec = ShareCards.servicePapers("جواز السفر", docs, "مكتب الجوازات")
        assertEquals(ShareCards.MAX_ROWS, spec.rows.size)
        assertTrue(spec.truncated)
        assertTrue(spec.rows.all { it.numbered })
        val text = ShareCards.shareText(spec, withImage = false)
        assertTrue(text.contains("1. ورقة 1"))
        assertTrue(text.contains("والباقي جوه التطبيق"))
        assertFalse(text.contains("ورقة 10"))
    }

    @Test fun trainAndMetroCards() {
        val train = ShareCards.train(
            "15", "القاهرة", "الإسكندرية", "الخميس 17 ديسمبر 2026",
            "12:15", "16:00", "3 س 45 د",
            listOf("درجة ثانية" to "65 ج.م"),
        )
        assertTrue(train.renderable)
        assertTrue(train.title.contains("قطار 15"))
        assertTrue(ShareCards.shareText(train, withImage = false).contains("قيام: 12:15"))

        val metro = ShareCards.metro("المعادي", "الاستاد", "15 ج.م", "17", "35 د", "مباشر بدون تبديل")
        assertTrue(metro.renderable)
        assertEquals("المعادي ← الاستاد", metro.title)
        assertTrue(ShareCards.shareText(metro, withImage = false).contains(ShareCards.DOWNLOAD_URL))
    }

    @Test fun productCardAndSafeFileName() {
        val spec = ShareCards.product(
            "لبن جهينة", "مش في قائمة المقاطعة", "ألبان", "مصر", listOf("لبن المراعي"),
        )
        assertTrue(spec.renderable)
        assertTrue(ShareCards.shareText(spec, withImage = false).contains("الحكم: مش في قائمة المقاطعة"))
        assertEquals("rafeeq-prayer.png", ShareCards.fileName("prayer"))
        assertEquals("rafeeq-etcpasswd.png", ShareCards.fileName("../etc/passwd"))
        assertEquals("rafeeq-card.png", ShareCards.fileName("///"))
    }

    @Test fun productCardEnglishCarriesHedgeAndSourceLabels() {
        val spec = ShareCards.product(
            "لبن جهينة", "Not boycotted", "Dairy", "مصر", listOf("لبن المراعي"),
            english = true,
        )
        assertEquals("Product guide", spec.tag)
        assertTrue(spec.rows.any { it.label == "Verdict" && it.value == "Not boycotted" })
        assertTrue(spec.rows.any { it.label == "Origin (Arabic source)" })
        assertTrue(spec.rows.any { it.label == "Alternative (Arabic source)" })
        assertTrue(spec.footnote.contains("doesn't mean it isn't boycotted"))
        val text = ShareCards.shareText(spec, withImage = false)
        assertTrue(text.contains("Verdict: Not boycotted"))
        assertTrue(text.endsWith("Download Rafeeq free: https://rafeeq-eg.pages.dev/"))
    }

    @Test fun servicePapersEnglishLabelsArabicSource() {
        val docs = (1..12).map { "ورقة $it" }
        val spec = ShareCards.servicePapers("جواز السفر", docs, "مكتب الجوازات", english = true)
        assertEquals("Documents (Arabic source)", spec.tag)
        assertTrue(spec.footnote.contains("shown in Arabic as researched"))
        val text = ShareCards.shareText(spec, withImage = false)
        assertTrue(text.contains("1. ورقة 1"))
        assertTrue(text.contains("and the rest is in the app"))
        assertTrue(text.endsWith("Download Rafeeq free: https://rafeeq-eg.pages.dev/"))
    }

    /**
     * The text that travels WITH the image (Ahmed, 19 Dec): one line and the link, nothing repeated. The image already
     * carries the times, the date and the button, so the old full text arrived as the same card twice.
     */
    @Test fun textBesideTheImageIsOneLineAndTheLink() {
        val spec = ShareCards.prayer(
            "القاهرة", "الخميس 17 ديسمبر 2026",
            listOf("الفجر" to "05:12 ص", "الظهر" to "11:51 ص"),
        )
        val text = ShareCards.shareText(spec)
        val lines = text.lines()
        assertEquals(2, lines.size)
        assertEquals("مواقيت الصلاة النهاردة — القاهرة", lines[0])
        assertEquals(ShareCards.DOWNLOAD_URL, lines[1])
        assertTrue("the times must not repeat beside the picture", !text.contains("05:12"))
        assertTrue("the link stands alone, so nothing can break it", !lines[1].contains(" "))
    }
}
