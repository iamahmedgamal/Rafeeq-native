package eg.rafeeq.app.worship

import eg.rafeeq.app.worship.ui.LISTEN_TITLE
import eg.rafeeq.app.worship.ui.stepSurah
import eg.rafeeq.app.worship.ui.surahLabel
import org.junit.Assert.assertNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The listening card's title and its two end-of-list rules. The reciter/surah fields label themselves. */
class ListenLogicTest {

    @Test fun previousFromTheFirstSurahGoesToTheLast() {
        assertEquals(114, stepSurah(1, -1))
    }

    @Test fun nextFromTheLastSurahGoesToTheFirst() {
        assertEquals(1, stepSurah(114, 1))
    }

    @Test fun theMiddleStepsOneAtATime() {
        assertEquals(2, stepSurah(1, 1))
        assertEquals(113, stepSurah(114, -1))
        assertEquals(50, stepSurah(49, 1))
    }

    @Test fun onlyTheNumberIsIsolatedSoItStaysOnTheRight() {
        val label = surahLabel(2, "البقرة")
        // The isolate closes right after the digits: the name is outside it, so RTL keeps the number first.
        assertEquals("\u20662\u2069. البقرة", label)
        assertTrue(label.startsWith("\u2066"))
        assertTrue(label.indexOf("\u2069") < label.indexOf("البقرة"))
    }

    @Test fun theCardCopyIsShort() {
        assertEquals("استماع للقرآن", LISTEN_TITLE)
    }

    // 2026-12-14: modern recordings from mp3quran's CDN (range-checked live),
    // modern voices first, and no silent substitution of another reciter.
    @Test fun sudaisPlaysTheModernRecording() {
        assertEquals(
            "https://cdn.mp3quran.net/audio/abdulrahman-sudais/r1/001.mp3",
            WorshipData.surahAudioUrl("ar.sudais", 1)
        )
        assertEquals(
            "https://cdn.mp3quran.net/audio/abdulrahman-sudais/r1/114.mp3",
            WorshipData.surahAudioUrl("ar.sudais", 114)
        )
    }

    @Test fun theDefaultReciterIsAModernVoice() {
        assertEquals("ar.muaiqly", WorshipData.RECITERS.first().id)
    }

    @Test fun recitersWhoGainedAWholeSurahCollectionNowHaveUrls() {
        // These five had no whole-surah URL and silently played العفاسي.
        for (id in listOf(
            "ar.khalefa-al-tunaiji-64kbps", "ar.ayman-sowaid-64kbps",
            "ar.yaser-salamah-128kbps", "ar.husary-128kbps-mujawwad",
            "ar.minshawy-teacher-128kbps"
        )) {
            assertTrue(id, WorshipData.surahAudioUrl(id, 36)?.endsWith("/036.mp3") == true)
        }
    }

    @Test fun recitersWithoutACollectionReturnNullNotAnotherVoice() {
        assertNull(WorshipData.surahAudioUrl("ar.parhizgar-48kbps", 1))
        assertNull(WorshipData.surahAudioUrl("ar.karim-mansoori-40kbps", 1))
        assertNull(WorshipData.surahAudioUrl("ar.nobody", 1))
    }

    @Test fun almostEveryReciterHasAWholeSurahUrl() {
        val withUrl = WorshipData.RECITERS.count { WorshipData.surahAudioUrl(it.id, 1) != null }
        assertEquals(37, withUrl)
        assertEquals(39, WorshipData.RECITERS.size)
    }

    @Test fun radioServersAreHttpsRadiojarEntryPoints() {
        assertTrue(WorshipData.RADIO_FALLBACKS.isNotEmpty())
        WorshipData.RADIO_FALLBACKS.forEach { url ->
            assertTrue(url, url.startsWith("https://") && url.contains("radiojar.com/8s5u5tpdtwzuv"))
        }
    }
}
