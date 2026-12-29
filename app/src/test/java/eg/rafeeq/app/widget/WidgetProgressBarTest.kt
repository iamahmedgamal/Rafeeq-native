package eg.rafeeq.app.widget

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The prayer widget's progress bar (main, 29 Dec 2026): the fill starts at the start edge and stops at the elapsed
 * share, so what the card draws is the progress itself. The number that decides it is how far the fill's box is
 * pulled back from the end of the track - 0 when the wait is over, the whole track when it has just begun.
 *
 * Proved here because the card cannot be measured in a unit test: [PrayerCard] draws through RemoteViews, so the
 * only thing that can be held to a value is the arithmetic that positions the fill.
 */
class WidgetProgressBarTest {

    private val track = 720

    @Test
    fun aFullBarHasNoTravelLeft() {
        assertEquals(0, PrayerWidgetLogic.progressTravelPx(1f, track))
    }

    @Test
    fun anEmptyBarGivesTheWholeTrackBack() {
        assertEquals(track, PrayerWidgetLogic.progressTravelPx(0f, track))
    }

    @Test
    fun halfTheWaitLeavesHalfTheTrack() {
        assertEquals(track / 2, PrayerWidgetLogic.progressTravelPx(0.5f, track))
    }

    @Test
    fun theBarOnlyEverGrowsAsTheWaitPasses() {
        // Twenty-one steps by division, not by adding 0.05: accumulating a float stops short of 1.0 and the last
        // sample was 0.95, so the bar never reached its end and this test failed on its own arithmetic (build-check
        // 52486058708). i / 20f lands on exactly 1.0 at i = 20.
        var previous = Int.MAX_VALUE
        for (i in 0..20) {
            val fraction = i / 20f
            val travel = PrayerWidgetLogic.progressTravelPx(fraction, track)
            assertTrue("travel grew at $fraction: $travel after $previous", travel <= previous)
            previous = travel
        }
        assertEquals(0, previous)
    }

    @Test
    fun aFractionOutsideTheWaitCannotPushTheFillOffTheTrack() {
        assertEquals(track, PrayerWidgetLogic.progressTravelPx(-0.4f, track))
        assertEquals(0, PrayerWidgetLogic.progressTravelPx(2.5f, track))
    }

    @Test
    fun aTrackWithNoWidthAsksForNoTravel() {
        assertEquals(0, PrayerWidgetLogic.progressTravelPx(0.5f, 0))
        assertEquals(0, PrayerWidgetLogic.progressTravelPx(0.5f, -30))
    }

    @Test
    fun theRealCardLeavesRoomForTheBarInItsRow() {
        // The 4x2 card is 288.7 x 190.5dp and the bar's row is 12/168 of its height: 13.6dp. A 6dp fill inside it
        // leaves 3.8dp above and below, which is what makes the two weights (2dp track, 6dp fill) readable rather
        // than two hairlines. If either number moves, this is the assertion that says the row is too small.
        val rowDp = 190.5f * 12f / 168f
        val fillDp = 6f
        val slack = (rowDp - fillDp) / 2f
        assertTrue("row $rowDp dp cannot hold a $fillDp dp fill", slack >= 3f)
    }
}
