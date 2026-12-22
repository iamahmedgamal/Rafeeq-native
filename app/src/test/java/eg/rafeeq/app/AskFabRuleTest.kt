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

    // Muse's ruling (main, 22 Dec) restores the locked rule the four tests below used to deny: the button hides on a
    // 24dp scroll DOWN and comes back on a 24dp scroll UP, in both the offset path and the shell's delta-only path.
    // The 20 Dec "always visible" stub is what these tests were pinning; the rule in AskFabRule.State never changed,
    // so the tests move to it rather than the code moving back.
    @Test fun scrollDownPastThresholdHides() {
        val s = AskFabRule.State()
        var scroll = 0f
        repeat(4) { scroll += 6f; s.onScroll(scrollDp = scroll, deltaDp = 6f) }
        assertFalse("four 6dp steps make 24dp down, and that hides it", s.visible)
    }

    @Test fun scrollUpPastThresholdBringsItBack() {
        val s = AskFabRule.State()
        s.onScroll(scrollDp = 400f, deltaDp = 400f)
        assertFalse("scrolling down hides it", s.visible)
        var scroll = 400f
        repeat(3) { scroll -= 8f; s.onScroll(scrollDp = scroll, deltaDp = -8f) }
        assertTrue("three 8dp steps up make 24dp and bring it back", s.visible)
    }

    @Test fun jitterAndStopKeepTheStateItWasIn() {
        val s = AskFabRule.State()
        assertTrue(s.onScroll(scrollDp = 10f, deltaDp = 10f))
        assertTrue(s.onScroll(scrollDp = 10f, deltaDp = 0f))
        assertTrue(s.onScroll(scrollDp = 13f, deltaDp = 3f))
        assertTrue("a reversal resets the run, so 22dp down and 3dp up is not 24 down", s.onScroll(scrollDp = 10f, deltaDp = -3f))
        assertTrue(s.visible)
    }

    @Test fun aScreenWhoseContentFitsStillShowsTheButton() {
        val s = AskFabRule.State()
        // Short content is the case the decision names: the button stays and the clearance keeps the content above
        // it. This is the reverse of the 20 Dec rule it replaces, and it moves in the same commit as the decision.
        assertTrue(s.onScroll(scrollDp = 0f, deltaDp = 0f, scrollable = false))
        assertTrue(s.onScroll(scrollDp = 120f, deltaDp = 40f, scrollable = false))
        assertTrue(s.visible)
    }

    @Test fun deltaOnlyShellPathFollowsTheSameRule() {
        val s = AskFabRule.State()
        assertTrue(s.onDelta(10f))
        assertTrue(s.onDelta(12f))
        assertFalse("24dp down the delta-only path hides it too", s.onDelta(2f))
        assertFalse(s.onDelta(-10f))
        assertTrue("24dp up brings it back", s.onDelta(-14f))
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
