package eg.rafeeq.app.ui.kit

import org.junit.Assert.*
import org.junit.Test

class MotionPolicyTest {
    @Test fun haloOnlyOnVisibleUntouchedUnsuppressedEntry() {
        for (shown in listOf(true, false)) for (played in listOf(true, false))
            for (interacted in listOf(true, false)) for (suppressed in listOf(true, false))
                assertEquals(
                    shown && !played && !interacted && !suppressed,
                    MotionPolicy.attentionAllowed(shown, played, interacted, suppressed),
                )
    }

    @Test fun timerSettlesOnlyOnVisibleMinuteChangeAndNotWhenSuppressed() {
        assertFalse(MotionPolicy.timeIndicatorChanged("5 س 56 د", "5 س 56 د", false))
        assertTrue(MotionPolicy.timeIndicatorChanged("5 س 56 د", "5 س 55 د", false))
        assertFalse(MotionPolicy.timeIndicatorChanged("5 س 56 د", "5 س 55 د", true))
        assertFalse(MotionPolicy.timeIndicatorChanged("5 س 56 د", "5 س 56 د", true))
    }

    @Test fun disabledAnimatorScaleAndInvalidValuesAreReduced() {
        for (scale in listOf(0f, -1f, Float.NaN, Float.POSITIVE_INFINITY))
            assertTrue(MotionPolicy.reduced(scale))
        for (scale in listOf(0.5f, 1f, 2f, 10f))
            assertFalse(MotionPolicy.reduced(scale))
    }

    @Test fun cardAndActionPressTargetsRestWhenReduced() {
        for (pressedAt in listOf(0.985f, 0.98f, 0.97f, 0.96f)) {
            assertEquals(1f, MotionPolicy.pressTarget(true, true, pressedAt), 0f)
            assertEquals(1f, MotionPolicy.pressTarget(false, true, pressedAt), 0f)
            assertEquals(pressedAt, MotionPolicy.pressTarget(true, false, pressedAt), 0f)
            assertEquals(1f, MotionPolicy.pressTarget(false, false, pressedAt), 0f)
        }
    }

    @Test fun tabsKeepGeometryStableWhenReduced() {
        for (active in listOf(true, false)) for (pressed in listOf(true, false))
            assertEquals(1f, MotionPolicy.tabTarget(active, pressed, true), 0f)
        assertEquals(1.06f, MotionPolicy.tabTarget(true, false, false), 0f)
        assertEquals(0.96f, MotionPolicy.tabTarget(true, true, false), 0f)
        assertEquals(1f, MotionPolicy.tabTarget(false, false, false), 0f)
    }
}
