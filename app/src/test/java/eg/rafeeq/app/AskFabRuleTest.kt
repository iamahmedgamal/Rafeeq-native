package eg.rafeeq.app
import eg.rafeeq.app.ui.EdgeClearance
import eg.rafeeq.app.ui.home.AskFabRule
import org.junit.Assert.*
import org.junit.Test

/** Ahmed agreed FAB: show at top, hide scrolling down, show up. */
class AskFabRuleTest {
    @Test fun rule() {
        assertTrue(AskFabRule.nextVisible(previous = false, scrollDp = 0f, deltaDp = 40f))
        assertTrue(AskFabRule.nextVisible(previous = true, scrollDp = 10f, deltaDp = 0f))
        assertFalse(AskFabRule.nextVisible(previous = true, scrollDp = 300f, deltaDp = 20f))
        assertTrue(AskFabRule.nextVisible(previous = false, scrollDp = 300f, deltaDp = -20f))
    }
    // Ahmed (recorded 7 Dec, confirmed 13 Dec): circular R logo, 44dp
    // visual, 48dp touch; clearance reserves offset+touch+gap = 164.
    @Test fun circleGeometry() {
        assertEquals(44f, EdgeClearance.FAB_SIZE_DP, 0f)
        assertEquals(48f, EdgeClearance.FAB_TOUCH_DP, 0f)
        assertEquals(164f, EdgeClearance.contentBottomClearanceDp(0f, 0f), 0f)
    }
}
