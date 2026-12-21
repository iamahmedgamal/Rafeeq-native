package eg.rafeeq.app.mushaf

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Guards Ahmed's 2026-12-21 swipe report («السحب لو هقلب الصفحة حاسس ان فيه تعليق»): a drag turns
 * the page on how far it actually travelled as a share of the screen, and it turns the way the
 * book reads. The old rule was a fixed 56dp on release, which turned a page on a short flick and
 * refused a long slow drag — and nothing moved under the finger, so the turn could not be felt.
 */
class MushafPageTurnTest {

    private val width = 1080f
    private val threshold = width * PAGE_TURN_FRACTION

    @Test
    fun arabicReaderTurnsForwardWhenTheFingerTravelsRight() {
        assertEquals(1, pageTurnFor(threshold, width, rtl = true))
        assertEquals(1, pageTurnFor(width * 0.6f, width, rtl = true))
        assertEquals(-1, pageTurnFor(-threshold, width, rtl = true))
    }

    @Test
    fun englishReaderTurnsTheOtherWay() {
        assertEquals(-1, pageTurnFor(threshold, width, rtl = false))
        assertEquals(1, pageTurnFor(-threshold, width, rtl = false))
    }

    @Test
    fun aShortDragIsNotATurn() {
        assertEquals(0, pageTurnFor(0f, width, rtl = true))
        assertEquals(0, pageTurnFor(threshold - 1f, width, rtl = true))
        assertEquals(0, pageTurnFor(-(threshold - 1f), width, rtl = false))
        // 40dp on a 1080px-wide phone is under the threshold: a nudge, not a page turn.
        assertEquals(0, pageTurnFor(120f, 1080f, rtl = true))
    }

    @Test
    fun theThresholdIsAShareOfTheScreenNotAFixedDp() {
        // The same finger travel turns a narrow screen and not a wide one.
        val travel = 200f
        assertEquals(1, pageTurnFor(travel, 900f, rtl = true))
        assertEquals(0, pageTurnFor(travel, 1400f, rtl = true))
    }

    @Test
    fun anUnmeasuredAreaNeverTurns() {
        assertEquals(0, pageTurnFor(500f, 0f, rtl = true))
        assertEquals(0, pageTurnFor(500f, 0f, rtl = false))
    }
}
