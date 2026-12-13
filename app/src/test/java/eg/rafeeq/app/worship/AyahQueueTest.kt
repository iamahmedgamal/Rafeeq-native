package eg.rafeeq.app.worship

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The page-as-queue rules the recitation strip will drive. */
class AyahQueueTest {

    private fun page(vararg ayahs: Pair<Int, String>) = MushafPage(
        page = 2, juz = 1, surahNum = 2, surahName = "البقرة",
        ayahs = ayahs.mapIndexed { i, (n, text) -> PageAyah(n, 2, "البقرة", i + 1, text) }
    )

    @Test fun buildsOneEntryPerAyahWithBothHosts() {
        val q = AyahQueue.of(page(1 to "أ", 2 to "ب"), "ar.alafasy")
        assertEquals(2, q.size)
        assertEquals("https://everyayah.com/data/Alafasy_128kbps/002001.mp3", q[0].urls[0])
        assertEquals(2, q[0].urls.size)
        assertEquals("البقرة", q[1].surahName)
    }

    @Test fun stepsThroughAndStopsAtTheEnd() {
        val q = AyahQueue.of(page(1 to "أ", 2 to "ب"), "ar.alafasy")
        assertEquals(1, AyahQueue.next(q, 0))
        assertNull(AyahQueue.next(q, 1))
    }

    @Test fun aNegativeIndexStartsAtTheFirstAyah() {
        val q = AyahQueue.of(page(1 to "أ"), "ar.alafasy")
        assertEquals(0, AyahQueue.next(q, -1))
        assertNull(AyahQueue.next(emptyList(), -1))
    }

    @Test fun aStaleIndexIsClamped() {
        val q = AyahQueue.of(page(1 to "أ", 2 to "ب"), "ar.alafasy")
        assertEquals(1, AyahQueue.clamp(q, 9))
        assertEquals(0, AyahQueue.clamp(q, -5))
        assertNull(AyahQueue.clamp(emptyList(), 0))
    }

    @Test fun noPageMeansNoQueue() {
        assertEquals(emptyList<QueuedAyah>(), AyahQueue.of(null, "ar.alafasy"))
    }

    /** Worship.jsx:519-528 - mid-page the next ayah plays, whatever the switch says. */
    @Test fun aMidPageEndPlaysTheNextAyah() {
        val q = AyahQueue.of(page(1 to "أ", 2 to "ب"), "ar.alafasy")
        assertEquals(AyahQueue.AyahEnd.Play(1), AyahQueue.afterEnded(q, 0, page = 2, autoAdvance = false))
        assertEquals(AyahQueue.AyahEnd.Play(1), AyahQueue.afterEnded(q, 0, page = 2, autoAdvance = true))
    }

    /** The last ayah turns the page when the switch is on, and stops when it is off. */
    @Test fun theLastAyahTurnsThePageOnlyWhenTheSwitchIsOn() {
        val q = AyahQueue.of(page(1 to "أ", 2 to "ب"), "ar.alafasy")
        assertEquals(AyahQueue.AyahEnd.TurnPage, AyahQueue.afterEnded(q, 1, page = 2, autoAdvance = true))
        assertEquals(AyahQueue.AyahEnd.Stop, AyahQueue.afterEnded(q, 1, page = 2, autoAdvance = false))
    }

    /** Page 604 has no next page: playback stops even with the switch on. */
    @Test fun theLastPageStops() {
        val q = AyahQueue.of(page(1 to "أ"), "ar.alafasy")
        assertEquals(AyahQueue.AyahEnd.Stop, AyahQueue.afterEnded(q, 0, page = MushafIndex.TOTAL_PAGES, autoAdvance = true))
    }

    /** As in legacy, a page with no ayahs never turns itself. */
    @Test fun anEmptyPageNeverTurnsItself() {
        assertEquals(AyahQueue.AyahEnd.Stop, AyahQueue.afterEnded(emptyList(), 0, page = 2, autoAdvance = true))
    }
}
