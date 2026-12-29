package eg.rafeeq.app.mushaf

import org.junit.Assert.*
import org.junit.Test

class FocusModeStateTest {
    @Test fun parsesAndEncodesSafely() {
        assertTrue(FocusModeState.parse("1"))
        assertTrue(FocusModeState.parse("true"))
        assertFalse(FocusModeState.parse("0"))
        assertFalse(FocusModeState.parse(null))
        assertEquals("1", FocusModeState.encode(true))
        assertEquals("0", FocusModeState.encode(false))
    }

    @Test fun suppressesSecondaryControlsWhenFocusModeIsOn() {
        assertFalse(FocusModeState.showSecondaryControls(focusMode = true, chromeVisible = true))
        assertFalse(FocusModeState.showSecondaryControls(focusMode = true, chromeVisible = false))
        assertTrue(FocusModeState.showSecondaryControls(focusMode = false, chromeVisible = true))
        assertFalse(FocusModeState.showSecondaryControls(focusMode = false, chromeVisible = false))
    }
}
