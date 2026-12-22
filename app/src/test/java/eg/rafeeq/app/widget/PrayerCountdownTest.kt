package eg.rafeeq.app.widget

import eg.rafeeq.app.ui.theme.NightModes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PrayerCountdownTest {

    @Test fun noSecondsAndWesternDigits() {
        assertEquals("بعد 45 د", PrayerCountdown.label(45L * 60_000L))
        assertEquals("بعد 1 س 23 د", PrayerCountdown.label(83L * 60_000L))
        assertEquals("بعد 2 س 0 د", PrayerCountdown.label(120L * 60_000L))
    }

    @Test fun roundsUpNeverUnderstates() {
        assertEquals("بعد 1 د", PrayerCountdown.label(1_000L))
        assertEquals("بعد 46 د", PrayerCountdown.label(45L * 60_000L + 1_000L))
    }

    @Test fun emptyWhenNothingRemains() {
        assertEquals("", PrayerCountdown.label(0L))
        assertEquals("", PrayerCountdown.label(-5_000L))
    }

    @Test fun minuteBoundaryIsStrictlyAfterNow() {
        assertEquals(60_500L, PrayerCountdown.nextMinuteBoundary(0L))
        assertEquals(120_500L, PrayerCountdown.nextMinuteBoundary(60_000L))
        assertTrue(PrayerCountdown.nextMinuteBoundary(61_234L) > 61_234L)
    }

    @Test fun nightModesSemantics() {
        assertTrue(NightModes.isDark("dark", systemDark = false))
        assertTrue(NightModes.isDark("amoled", systemDark = false))
        assertTrue(NightModes.isAmoled("amoled"))
        assertFalse(NightModes.isAmoled("dark"))
        assertFalse(NightModes.isDark("light", systemDark = true))
        assertTrue(NightModes.isDark("system", systemDark = true))
        // A phone that never chose follows the system (Ahmed, 22 Dec 2026: the 465 build rendered light on a
        // dark phone). Only a saved valid choice is returned untouched.
        assertFalse(NightModes.isDark(null, systemDark = false))
        assertEquals(NightModes.SYSTEM, NightModes.normalise("bogus"))
    }
}
