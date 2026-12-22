package eg.rafeeq.app

import eg.rafeeq.app.core.HapticAction
import eg.rafeeq.app.core.Haptics
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The three things Ahmed asked to see proven (22 Dec), as rules rather than a screenshot — a vibration cannot be
 * photographed:
 *
 * 1. the six confirmations tick,
 * 2. a tab switch never does,
 * 3. the strength setting is obeyed, including "off" meaning silence.
 */
class HapticsRuleTest {

    private val confirmations = listOf(
        HapticAction.SEND, HapticAction.SAVE, HapticAction.SCAN,
        HapticAction.BOOK, HapticAction.PAY, HapticAction.DELETE_CONFIRM,
    )

    @Test fun everyConfirmationTicks() {
        for (action in confirmations) {
            assertTrue("$action must tick at the default level", Haptics.shouldConfirm("light", action))
        }
    }

    @Test fun aTabSwitchNeverTicks() {
        for (level in Haptics.LEVELS) {
            assertFalse("a tab switch must never tick (level $level)", Haptics.shouldConfirm(level, HapticAction.TAB_SWITCH))
        }
    }

    @Test fun offMeansSilence() {
        for (action in confirmations) {
            assertFalse("$action must be silent when the setting is off", Haptics.shouldConfirm("off", action))
        }
    }

    @Test fun everyStrengthTicks() {
        for (level in listOf("light", "medium", "heavy")) {
            for (action in confirmations) {
                assertTrue("$action must tick at level $level", Haptics.shouldConfirm(level, action))
            }
        }
    }

    @Test fun anUnreadableLevelFallsBackToTicking() {
        // Same rule AppSettings applies to a corrupted preference: read it as "light" rather than silence.
        assertTrue(Haptics.shouldConfirm("", HapticAction.SAVE))
        assertTrue(Haptics.shouldConfirm("LOUD", HapticAction.SAVE))
        // " off " with stray spaces is still off: the setting is read trimmed, like everywhere else.
        assertFalse(Haptics.shouldConfirm(" OFF ", HapticAction.SAVE))
    }
}
