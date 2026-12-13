package eg.rafeeq.app.worship

import org.junit.Assert.assertEquals
import org.junit.Test

/** buildEveryAyahUrls against data/worship.js:51-59, including the parts the first port dropped. */
class EveryAyahUrlTest {

    @Test fun buildsTheTwoHostsWithThePaddedName() {
        val urls = WorshipData.buildEveryAyahUrls("ar.alafasy", 2, 7)
        assertEquals(
            listOf(
                "https://everyayah.com/data/Alafasy_128kbps/002007.mp3",
                "https://mirrors.quranicaudio.com/everyayah/Alafasy_128kbps/002007.mp3"
            ),
            urls
        )
    }

    @Test fun anUnknownReciterFallsBackToHusary() {
        val urls = WorshipData.buildEveryAyahUrls("ar.nobody", 1, 1)
        assertEquals("https://everyayah.com/data/Husary_128kbps/001001.mp3", urls[0])
    }

    @Test fun theSurahAndAyahAreClamped() {
        assertEquals("https://everyayah.com/data/Alafasy_128kbps/114001.mp3", WorshipData.buildEveryAyahUrls("ar.alafasy", 200, 0)[0])
        assertEquals("https://everyayah.com/data/Alafasy_128kbps/001001.mp3", WorshipData.buildEveryAyahUrls("ar.alafasy", -3, -9)[0])
    }

    @Test fun everyReciterHasAFolder() {
        WorshipData.RECITERS.forEach { r ->
            val url = WorshipData.buildEveryAyahUrls(r.id, 1, 1)[0]
            assertEquals(true, url.endsWith("001001.mp3"))
            assertEquals(true, url.contains(WorshipData.EVERYAYAH_FOLDERS.getValue(r.id)))
        }
    }
}
