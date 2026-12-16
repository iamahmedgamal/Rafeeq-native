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
    // Ahmed 17 Dec: labelled pill, 48dp tall, clearance reserves it fully.
    @Test fun pillGeometry() {
        assertEquals(48f, EdgeClearance.FAB_SIZE_DP, 0f)
        assertTrue(EdgeClearance.contentBottomClearanceDp(0f, 0f) >=
            EdgeClearance.FAB_BOTTOM_OFFSET_DP + EdgeClearance.FAB_SIZE_DP)
    }
}
