package eg.rafeeq.app
import eg.rafeeq.app.ui.EdgeClearance
import eg.rafeeq.app.ui.home.AskFabRule
import org.junit.Assert.*
import org.junit.Test

/**
 * Muse's decision, 20 Dec, through main: «الزر يفضل عائم دائمًا، والمحتوى القصير يقف فوقه». The button floats on
 * every screen — no scroll hides it and no screen keeps it away — and the bottom clearance (164dp) is what stops
 * short content under it. The old hide-on-scroll machine and its six tests went with the decision.
 */
class AskFabRuleTest {
    @Test fun visibleOnArrivalAtTop() {
        val s = AskFabRule.State()
        assertTrue(s.visible)
        assertTrue(s.onScroll(scrollDp = 0f, deltaDp = 0f))
        assertTrue(s.onScroll(scrollDp = 10f, deltaDp = 10f))
    }

    @Test fun scrollDownNeverHides() {
        val s = AskFabRule.State()
        var scroll = 0f
        repeat(10) { scroll += 6f; s.onScroll(scrollDp = scroll, deltaDp = 6f) }
        assertTrue(s.visible)
        assertTrue(s.onScroll(scrollDp = 3000f, deltaDp = 3000f))
        assertTrue(s.visible)
    }

    @Test fun scrollUpNeverHides() {
        val s = AskFabRule.State()
        assertTrue(s.onScroll(scrollDp = 300f, deltaDp = 300f))
        assertTrue(s.onScroll(scrollDp = 290f, deltaDp = -10f))
        assertTrue(s.onScroll(scrollDp = 0f, deltaDp = -290f))
    }

    @Test fun jitterAndStopKeepItVisible() {
        val s = AskFabRule.State()
        assertTrue(s.onScroll(scrollDp = 300f, deltaDp = 300f))
        assertTrue(s.onScroll(scrollDp = 300f, deltaDp = 0f))
        assertTrue(s.onScroll(scrollDp = 303f, deltaDp = 3f))
        assertTrue(s.onScroll(scrollDp = 300f, deltaDp = -3f))
    }

    @Test fun aScreenWhoseContentFitsStillShowsTheButton() {
        val s = AskFabRule.State()
        // Short content is the case the decision names: the button stays and the clearance keeps the content above
        // it. This is the reverse of the 20 Dec rule it replaces, and it moves in the same commit as the decision.
        assertTrue(s.onScroll(scrollDp = 0f, deltaDp = 0f, scrollable = false))
        assertTrue(s.onScroll(scrollDp = 120f, deltaDp = 40f, scrollable = false))
        assertTrue(s.visible)
    }

    @Test fun deltaOnlyShellPathStaysVisible() {
        val s = AskFabRule.State()
        assertTrue(s.onDelta(10f))
        assertTrue(s.onDelta(200f))
        assertTrue(s.onDelta(-10f))
        assertTrue(s.onDelta(-200f))
        assertTrue(s.onDelta(-5f, atTop = true))
        s.reset()
        assertTrue(s.visible)
        assertTrue(s.onDelta(-5f, atTop = true))
    }

    // Ahmed (recorded 7 Dec, confirmed 13 Dec): circular R logo, 44dp
    // visual inside a 48dp touch target. (The old "clearance = 164" line here counted a 72dp offset that no
    // longer exists: the pill is placed from the measured bar and the band is the touch target plus the gap.)
    @Test fun circleGeometry() {
        assertEquals(44f, EdgeClearance.FAB_SIZE_DP, 0f)
        assertEquals(48f, EdgeClearance.FAB_TOUCH_DP, 0f)
    }
}
