package eg.rafeeq.app.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class FullScreenInsetsTest {

    @Test fun bottomActionClearsNavBarAtAnyHeight() {
        assertEquals(16f, StandaloneClearance.bottomActionDp(0f), 0.001f)
        assertEquals(40f, StandaloneClearance.bottomActionDp(24f), 0.001f)
        assertEquals(64f, StandaloneClearance.bottomActionDp(48f), 0.001f)
    }

    @Test fun imeInsetIsNotAddedToNavInset() {
        // Keyboard taller than nav bar: clear the keyboard only.
        assertEquals(316f, StandaloneClearance.bottomActionWithImeDp(24f, 300f), 0.001f)
        // Keyboard closed: same as nav-only clearance.
        assertEquals(40f, StandaloneClearance.bottomActionWithImeDp(24f, 0f), 0.001f)
    }

    @Test fun negativeInsetsNeverPullActionOffScreen() {
        assertEquals(16f, StandaloneClearance.bottomActionDp(-10f), 0.001f)
        assertEquals(16f, StandaloneClearance.bottomActionWithImeDp(-10f, -5f), 0.001f)
    }
}
