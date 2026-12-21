package eg.rafeeq.app.mushaf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The mp3quran v4 client against the responses the API really returned on
 * 2026-12-21 (captured in `app/src/test/resources/mp3quran/`). Every value
 * asserted here is a value read out of the live answer, so a change in the
 * API's shape shows up as a red test rather than a silent empty list.
 */
class Mp3QuranV4Test {

    private fun api(json: String) = Mp3QuranV4(Mp3QuranTestSupport.jsonHttp(json))

    @Test fun recitersComeBackWithTheirPermanentCode() {
        val rows = api(Mp3QuranTestSupport.fixture("reciters-q-hussary.json"))
            .parseReciters(Mp3QuranTestSupport.fixture("reciters-q-hussary.json"))

        assertEquals(2, rows.size)
        assertEquals("mahmoud-husary", rows[0].code)
        assertEquals("محمود خليل الحصري", rows[0].nameAr)
        assertEquals("Mahmoud Khalil Al-Hussary", rows[0].nameLatin)
        assertEquals(6, rows[0].recitationCount)
        assertEquals("hussain-sheikh", rows[1].code)
    }

    @Test fun recitationCarriesCoverageAudioBaseAndTimingFlag() {
        val rows = api(Mp3QuranTestSupport.fixture("recitations-mahmoud-husary.json"))
            .parseRecitations(Mp3QuranTestSupport.fixture("recitations-mahmoud-husary.json"))

        assertTrue(rows.isNotEmpty())
        val first = rows[0]
        assertEquals("mahmoud-husary/r1", first.code)
        assertEquals("mahmoud-husary", first.reciterCode)
        assertEquals("محمود خليل الحصري", first.reciterNameAr)
        assertTrue(first.hasAyahTimings)
        assertTrue(first.complete)
        assertEquals(114, first.surahs.size)
        assertEquals(1, first.surahs.first())
        assertEquals(114, first.surahs.last())
        assertEquals("https://server13.mp3quran.net/husr/", first.audioBase)
        assertEquals("{surah:03d}.mp3", first.fileTemplate)
        assertTrue(first.covers(114))
    }

    @Test fun surahAudioTakesTheUrlFromThePayloadNotFromATemplate() {
        val audio = api(Mp3QuranTestSupport.fixture("surah-1.json"))
            .parseSurahAudio(Mp3QuranTestSupport.fixture("surah-1.json"))

        requireNotNull(audio)
        assertEquals(1, audio.surah)
        assertEquals(57_000L, audio.durationMs)
        // The live answer for mahmoud-husary/r1 is server13, while the docs
        // example shows cdn.mp3quran.net/audio/... — the payload wins.
        assertEquals("https://server13.mp3quran.net/husr/001.mp3", audio.url)
        assertEquals(
            setOf(
                Mp3QuranV4.TimingLevel.AYAH,
                Mp3QuranV4.TimingLevel.WORD,
                Mp3QuranV4.TimingLevel.LETTER,
                Mp3QuranV4.TimingLevel.PHONEME
            ),
            audio.levels
        )
    }

    @Test fun ayahTimingsParseIntoMillisecondSpans() {
        val spans = api(Mp3QuranTestSupport.fixture("ayah-timings-1.json"))
            .parseAyahTimings(Mp3QuranTestSupport.fixture("ayah-timings-1.json"))

        assertEquals(7, spans.size)
        assertEquals(Mp3QuranV4.AyahSpan(1, 6_409, 12_360), spans[0])
        assertEquals(Mp3QuranV4.AyahSpan(7, 39_750, 53_940), spans.last())
    }

    @Test fun basmalahIsKeptAsAyahZeroInTheParse() {
        // Surah 2 opens with the basmalah as ayah 0; the parse keeps it and
        // AyahTimeline is what decides it is not an ayah of the surah.
        val spans = api(Mp3QuranTestSupport.fixture("ayah-timings-2.json"))
            .parseAyahTimings(Mp3QuranTestSupport.fixture("ayah-timings-2.json"))

        assertEquals(0, spans.first().ayah)
        assertEquals(297L, spans.first().startMs)
        assertTrue(spans.any { it.ayah == 1 })
    }

    @Test fun wordTimingsParseWithOccurrence() {
        val words = api(Mp3QuranTestSupport.fixture("word-timings-1-1.json"))
            .parseWordTimings(Mp3QuranTestSupport.fixture("word-timings-1-1.json"))

        assertEquals(4, words.size)
        assertEquals(Mp3QuranV4.WordSpan(1, 1, 6_409, 6_947, 1), words[0])
        assertEquals(4, words[3].word)
    }

    @Test fun aFailedFetchIsReportedAsFailedNotAsAnEmptyAnswer() {
        val api = Mp3QuranV4(Mp3QuranTestSupport.FakeHttp(ByteArray(0), status = 503))
        val outcome = api.ayahTimings("mahmoud-husary/r1", 1)
        assertTrue(outcome is Mp3QuranV4.Outcome.Failed)
    }

    @Test fun aSuccessfulFetchParsesThroughTheHttpSeam() {
        val http = Mp3QuranTestSupport.jsonHttp(Mp3QuranTestSupport.fixture("ayah-timings-1.json"))
        val api = Mp3QuranV4(http)
        val outcome = api.ayahTimings("mahmoud-husary/r1", 1)

        assertTrue(outcome is Mp3QuranV4.Outcome.Ok)
        assertEquals(7, (outcome as Mp3QuranV4.Outcome.Ok).value.size)
        assertEquals(
            "https://api.mp3quran.net/v4/recitations/mahmoud-husary/r1/surahs/1/ayah-timings",
            http.requested.single()
        )
    }

    @Test fun urlsPointAtTheV4Host() {
        assertEquals(
            "https://api.mp3quran.net/v4/reciters?q=hussary",
            Mp3QuranV4.recitersUrl("hussary")
        )
        assertEquals("https://api.mp3quran.net/v4/reciters", Mp3QuranV4.recitersUrl(null))
        assertEquals(
            "https://api.mp3quran.net/v4/recitations/mahmoud-husary/r1/surahs/1",
            Mp3QuranV4.surahUrl("mahmoud-husary/r1", 1)
        )
        assertEquals(
            "https://api.mp3quran.net/v4/recitations/mahmoud-husary/r1/surahs/1/word-timings?ayah=3",
            Mp3QuranV4.wordTimingsUrl("mahmoud-husary/r1", 1, 3)
        )
        assertFalse(Mp3QuranV4.API_BASE.contains("mp3quran.net/api"))
    }

    @Test fun theReciterListFollowsItsCursorToTheNextPage() {
        // The API caps a page at 200 rows and hands the rest through
        // links.next; today's whole catalogue is 246 reciters in 2 pages.
        val page1 = "{\"data\":[{\"code\":\"a\",\"name\":\"أ\",\"name_latin\":\"A\",\"recitation_count\":1}]," +
            "\"links\":{\"next\":\"/v4/reciters?limit=200&cursor=xyz\"}}"
        val page2 = "{\"data\":[{\"code\":\"b\",\"name\":\"ب\",\"name_latin\":\"B\",\"recitation_count\":2}]," +
            "\"links\":{}}"
        val http = Mp3QuranTestSupport.RoutingHttp(
            mapOf(
                "https://api.mp3quran.net/v4/reciters?limit=200" to page1,
                "https://api.mp3quran.net/v4/reciters?limit=200&cursor=xyz" to page2
            )
        )
        val outcome = Mp3QuranV4(http).allReciters(null)

        assertTrue(outcome is Mp3QuranV4.Outcome.Ok)
        assertEquals(listOf("a", "b"), (outcome as Mp3QuranV4.Outcome.Ok).value.map { it.code })
        assertEquals(2, http.requested.size)
    }

    @Test fun aSecondPageThatFailsKeepsTheFirstPage() {
        val page1 = "{\"data\":[{\"code\":\"a\",\"name\":\"أ\",\"name_latin\":\"A\",\"recitation_count\":1}]," +
            "\"links\":{\"next\":\"/v4/reciters?limit=200&cursor=missing\"}}"
        val http = Mp3QuranTestSupport.RoutingHttp(
            mapOf("https://api.mp3quran.net/v4/reciters?limit=200" to page1)
        )
        val outcome = Mp3QuranV4(http).allReciters(null)

        assertTrue(outcome is Mp3QuranV4.Outcome.Ok)
        assertEquals(1, (outcome as Mp3QuranV4.Outcome.Ok).value.size)
    }

    @Test fun cursorPathsResolveAgainstTheHostNotTheVersionedBase() {
        assertEquals(
            "https://api.mp3quran.net/v4/reciters?limit=200&cursor=xyz",
            Mp3QuranV4.absoluteUrl("/v4/reciters?limit=200&cursor=xyz")
        )
        // /v4/v4/reciters is a 404, which is what doubling the base produced.
        assertFalse(Mp3QuranV4.absoluteUrl("/v4/reciters").contains("/v4/v4/"))
        assertEquals(
            "https://api.mp3quran.net/v4/reciters?limit=200",
            Mp3QuranV4.recitersUrl(null, 200)
        )
    }

    @Test fun fallbackUrlComesFromTheRecitationsOwnBaseAndIsNullWithoutOne() {
        val rows = Mp3QuranV4(Mp3QuranTestSupport.jsonHttp("{}"))
            .parseRecitations(Mp3QuranTestSupport.fixture("recitations-mahmoud-husary.json"))
        assertEquals(
            "https://server13.mp3quran.net/husr/001.mp3",
            Mp3QuranV4.fallbackAudioUrl(rows[0], 1)
        )
        assertNull(
            Mp3QuranV4.fallbackAudioUrl(rows[0].copy(audioBase = null), 1)
        )
    }
}
