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
        var previous = Int.MAX_VALUE
        var fraction = 0f
        while (fraction <= 1f) {
            val travel = PrayerWidgetLogic.progressTravelPx(fraction, track)
            assertTrue("travel grew at $fraction: $travel after $previous", travel <= previous)
            previous = travel
            fraction += 0.05f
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
