package eg.rafeeq.app
import eg.rafeeq.app.ui.EdgeClearance
import eg.rafeeq.app.ui.home.AskFabRule
import org.junit.Assert.*
import org.junit.Test

/**
 * Ahmed's FAB rule (revised 2026-12-18 after the 4bba0ded screenshot
 * review): hidden on arrival so the first viewport is read uncovered,
 * hide on scroll down, show on scroll up or on returning to the top,
 * never a timed auto-return over the text being read.
 */
class AskFabRuleTest {
    @Test fun hiddenOnArrivalAtTop() {
        val s = AskFabRule.State()
        assertFalse(s.visible)
        // Sitting at the top without having scrolled keeps it hidden.
        assertFalse(s.onScroll(scrollDp = 0f, deltaDp = 0f))
        assertFalse(s.onScroll(scrollDp = 10f, deltaDp = 10f))
    }

    @Test fun slowScrollDownAccumulatesAndHides() {
        val s = AskFabRule.State()
        // Many small events: no single delta crosses the threshold, the
        // accumulation must. (The old per-event rule never hid here.)
        var scroll = 0f
        repeat(10) { scroll += 6f; s.onScroll(scrollDp = scroll, deltaDp = 6f) }
        assertFalse(s.visible)
    }

    @Test fun scrollUpShowsAndReturnToTopShows() {
        val s = AskFabRule.State()
        s.onScroll(scrollDp = 300f, deltaDp = 300f)
        assertFalse(s.visible)
        // Scrolling back up past the accumulated threshold shows it.
        assertFalse(s.onScroll(scrollDp = 290f, deltaDp = -10f))
        assertTrue(s.onScroll(scrollDp = 270f, deltaDp = -20f))
        // Down again hides; returning to the top shows.
        assertFalse(s.onScroll(scrollDp = 320f, deltaDp = 50f))
        assertTrue(s.onScroll(scrollDp = 0f, deltaDp = -320f))
    }

    @Test fun jitterAndStopHoldState() {
        val s = AskFabRule.State()
        s.onScroll(scrollDp = 300f, deltaDp = 300f)
        // Stopping (zero delta) never brings it back over the text.
        assertFalse(s.onScroll(scrollDp = 300f, deltaDp = 0f))
        // Small jitter in either direction holds the state.
        assertFalse(s.onScroll(scrollDp = 303f, deltaDp = 3f))
        assertFalse(s.onScroll(scrollDp = 300f, deltaDp = -3f))
    }

    @Test fun aScreenWhoseContentFitsKeepsTheButtonAway() {
        val s = AskFabRule.State()
        // Content fits the viewport: there is nothing to scroll, so the button that exists to travel the page has
        // no job there (main, 20 Dec). It used to show at once on exactly those screens, floating over the last
        // card; that is reversed here, in the same commit as the rule.
        assertFalse(s.onScroll(scrollDp = 0f, deltaDp = 0f, scrollable = false))
        // And it stays away through any scroll event the screen still reports.
        assertFalse(s.onScroll(scrollDp = 120f, deltaDp = 40f, scrollable = false))
    }

    @Test fun deltaOnlyShellPath() {
        val s = AskFabRule.State()
        // LazyColumn screens publish no offset; nested deltas drive it.
        assertFalse(s.onDelta(10f))
        assertFalse(s.onDelta(20f)) // accumulated past threshold: hidden
        assertFalse(s.onDelta(-10f))
        assertTrue(s.onDelta(-20f)) // accumulated up: shown
        // A known top after having scrolled shows it too.
        assertFalse(s.onDelta(50f))
        assertTrue(s.onDelta(-5f, atTop = true))
        // Reset is a new arrival: hidden again.
        s.reset()
        assertFalse(s.visible)
        assertFalse(s.onDelta(-5f, atTop = true))
    }

    // Ahmed (recorded 7 Dec, confirmed 13 Dec): circular R logo, 44dp
    // visual, 48dp touch; clearance reserves offset+touch+gap = 164.
    @Test fun circleGeometry() {
        assertEquals(44f, EdgeClearance.FAB_SIZE_DP, 0f)
        assertEquals(48f, EdgeClearance.FAB_TOUCH_DP, 0f)
        assertEquals(164f, EdgeClearance.contentBottomClearanceDp(0f, 0f), 0f)
    }
}
