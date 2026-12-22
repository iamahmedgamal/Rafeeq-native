package eg.rafeeq.app.mushaf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The catalogue adapter: live reciters, cached when offline, and the mapping
 * onto the reciter shape the existing player already understands.
 */
class Mp3QuranCatalogTest {

    private class MapStore : MushafKeyValue {
        val map = mutableMapOf<String, String>()
        override fun get(key: String): String? = map[key]
        override fun set(key: String, value: String) {
            map[key] = value
        }

        override fun remove(key: String) {
            map.remove(key)
        }
    }

    private fun catalog(json: String, store: MushafKeyValue = MapStore()) =
        Mp3QuranCatalog(Mp3QuranV4(Mp3QuranTestSupport.jsonHttp(json)), store)

    @Test fun recitationsAreListedWithTheirRiwayahAndStyle() {
        val entries = catalog(Mp3QuranTestSupport.fixture("recitations-mahmoud-husary.json"))
            .recitationsOf("mahmoud-husary")

        assertTrue(entries is Mp3QuranV4.Outcome.Ok)
        val first = (entries as Mp3QuranV4.Outcome.Ok).value.first()
        assertEquals("mahmoud-husary/r1", first.recitationCode)
        assertEquals("محمود خليل الحصري — حَفْص عَن عَاصِم (مرتل)", first.nameAr)
        assertEquals(114, first.surahCount)
        assertTrue(first.playable)
        assertTrue(first.timed)
    }

    @Test fun aStoredRecitationStillNamesItsReciter() {
        // The upgrade case behind shots 76-78: the recitation is stored, the reciter key is not, and the screen's box
        // showed «اختر القارئ» while the download ran with a real choice. The recitation's own code names the reciter.
        val store = MapStore()
        store.set(Mp3QuranCatalog.KEY_SELECTED_RECITATION, "mahmoud-husary/r1")
        assertEquals("mahmoud-husary", catalog("{}", store).selectedReciterCode)
        // An explicit choice still wins, and an unexpected code shape degrades to no name rather than a wrong one.
        store.set(Mp3QuranCatalog.KEY_SELECTED_RECITER, "abdul-basit")
        assertEquals("abdul-basit", catalog("{}", store).selectedReciterCode)
        store.remove(Mp3QuranCatalog.KEY_SELECTED_RECITER)
        store.set(Mp3QuranCatalog.KEY_SELECTED_RECITATION, "nodivider")
        assertNull(catalog("{}", store).selectedReciterCode)
    }

    @Test fun everyLiveRecitationCodeNamesItsReciter() {
        // The derivation above is only sound while mp3quran keeps spelling recitation codes `<reciter>/<style>`.
        // This reads the six real recitations kept from 2026-12-21 and fails if the catalogue changes the shape.
        val recitations = (Mp3QuranV4(Mp3QuranTestSupport.jsonHttp("{}"))
            .parseRecitations(Mp3QuranTestSupport.fixture("recitations-mahmoud-husary.json")) as Mp3QuranV4.Outcome.Ok).value
        assertTrue(recitations.isNotEmpty())
        for (r in recitations) {
            assertTrue("recitation ${r.code} does not start with reciter ${r.reciterCode}", r.code.startsWith(r.reciterCode + "/"))
            assertEquals(r.reciterCode, Mp3QuranCatalog.reciterCodeOf(r.code))
        }
    }

    @Test fun aPlayableRecitationLandsOnTheExactVerifiedAudioUrl() {
        val recitation = Mp3QuranV4(Mp3QuranTestSupport.jsonHttp("{}"))
            .parseRecitations(Mp3QuranTestSupport.fixture("recitations-mahmoud-husary.json"))
            .first()
        val reciter = requireNotNull(Mp3QuranCatalog.asReciter(recitation))

        assertEquals("mahmoud-husary/r1", reciter.id)
        assertEquals("https://server13.mp3quran.net/husr", reciter.surahBase)
        assertEquals(
            listOf("https://server13.mp3quran.net/husr/001.mp3"),
            MushafReciters.surahAudioUrls(reciter, 1)
        )
    }

    @Test fun anUnknownAudioTemplateIsNotPlayedFromAGuessedUrl() {
        val recitation = Mp3QuranV4(Mp3QuranTestSupport.jsonHttp("{}"))
            .parseRecitations(Mp3QuranTestSupport.fixture("recitations-mahmoud-husary.json"))
            .first()

        val odd = recitation.copy(fileTemplate = "{surah}.mp3")
        assertNull(Mp3QuranCatalog.asReciter(odd))
        assertFalse(Mp3QuranCatalog.entryOf(odd).playable)
        assertFalse(Mp3QuranCatalog.entryOf(odd).timed)

        assertNull(Mp3QuranCatalog.asReciter(recitation.copy(audioBase = null)))
        assertNull(Mp3QuranCatalog.asReciter(recitation.copy(audioBase = "file:///local")))
    }

    @Test fun theReciterListIsCachedSoThePickerOpensOffline() {
        val store = MapStore()
        val live = Mp3QuranCatalog(
            Mp3QuranV4(Mp3QuranTestSupport.jsonHttp(Mp3QuranTestSupport.fixture("reciters-q-hussary.json"))),
            store
        )
        assertTrue(live.reciters(null) is Mp3QuranV4.Outcome.Ok)
        assertTrue(store.map[MP3QURAN_RECITERS_KEY]!!.contains("mahmoud-husary"))

        val offline = Mp3QuranCatalog(Mp3QuranV4(Mp3QuranTestSupport.FakeHttp(ByteArray(0), status = 503)), store)
        val cached = offline.reciters(null)
        assertTrue(cached is Mp3QuranV4.Outcome.Ok)
        assertEquals(2, (cached as Mp3QuranV4.Outcome.Ok).value.size)
        assertEquals(2, offline.cachedReciters().size)
    }

    @Test fun aSearchDoesNotBecomeTheOfflineCache() {
        val store = MapStore()
        val live = Mp3QuranCatalog(
            Mp3QuranV4(Mp3QuranTestSupport.jsonHttp(Mp3QuranTestSupport.fixture("reciters-q-hussary.json"))),
            store
        )
        assertTrue(live.reciters("hussary") is Mp3QuranV4.Outcome.Ok)
        assertNull(store.map[MP3QURAN_RECITERS_KEY])
        assertTrue(live.cachedReciters().isEmpty())
    }

    @Test fun aChosenRecitationSurvivesInTheStore() {
        val store = MapStore()
        val catalog = Mp3QuranCatalog(Mp3QuranV4(Mp3QuranTestSupport.jsonHttp("{}")), store)
        assertNull(catalog.selectedRecitationCode)

        catalog.selectedRecitationCode = "mahmoud-husary/r1"
        assertEquals("mahmoud-husary/r1", catalog.selectedRecitationCode)
        assertEquals("mahmoud-husary/r1", store.map[MP3QURAN_SELECTED_KEY])

        catalog.selectedRecitationCode = null
        assertNull(catalog.selectedRecitationCode)
    }

    private companion object {
        const val MP3QURAN_RECITERS_KEY = Mp3QuranCatalog.KEY_RECITERS_JSON
        const val MP3QURAN_SELECTED_KEY = Mp3QuranCatalog.KEY_SELECTED_RECITATION
    }
}
