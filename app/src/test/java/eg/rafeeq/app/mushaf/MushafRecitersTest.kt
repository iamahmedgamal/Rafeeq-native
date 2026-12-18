package eg.rafeeq.app.mushaf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The 2026-12-14 reciter refresh: modern voices first, mp3quran bases, ids stable. */
class MushafRecitersTest {

    @Test fun modernVoicesComeFirstAndDefaultIsMaher() {
        assertEquals("ar.muaiqly", MushafReciters.default().id)
        assertEquals(
            listOf("ar.muaiqly", "ar.sudais", "ar.dussary", "ar.alafasy"),
            MushafReciters.ALL.take(4).map { it.id }
        )
    }

    @Test fun sudaisBaseIsTheModernMp3quranRecording() {
        val sudais = MushafReciters.byId("ar.sudais")!!
        assertEquals(
            listOf(
                "https://cdn.mp3quran.net/audio/abdulrahman-sudais/r1/001.mp3",
                "https://download.quranicaudio.com/quran/abdurrahmaan_as-sudays/001.mp3"
            ),
            MushafReciters.surahAudioUrls(sudais, 1)
        )
    }

    @Test fun onlyTwoRecitersHaveNoWholeSurahCollection() {
        val without = MushafReciters.ALL.filter { it.surahBase == null }.map { it.id }
        assertEquals(listOf("ar.parhizgar-48kbps", "ar.karim-mansoori-40kbps"), without)
        // Ayah playback still works for them; whole-surah returns empty, never a substitute.
        val parhizgar = MushafReciters.byId("ar.parhizgar-48kbps")!!
        assertTrue(MushafReciters.surahAudioUrls(parhizgar, 1).isEmpty())
        assertTrue(MushafReciters.ayahAudioUrls(parhizgar, 1, 1).isNotEmpty())
    }

    @Test fun everyReciterKeepsAnEveryAyahFolder() {
        assertEquals(39, MushafReciters.ALL.size)
        MushafReciters.ALL.forEach { r ->
            assertTrue(r.id, MushafReciters.ayahAudioUrls(r, 2, 255).first().endsWith("002255.mp3"))
        }
    }

    @Test fun legacySavedIdsStillResolve() {
        assertEquals("ar.hudhaify-128kbps", MushafReciters.byId("ar.hudhaify")?.id)
        assertEquals("ar.ghamadi-40kbps", MushafReciters.byId("ar.ghamdi")?.id)
    }
}
