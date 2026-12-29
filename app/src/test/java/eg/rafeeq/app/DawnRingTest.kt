package eg.rafeeq.app

import eg.rafeeq.app.dawn.DawnRing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The backup ring's three rules, on the pure logic: it keeps coming, it stops when the morning is proved, and it
 * stops at sunrise. The Android half (setAndAllowWhileIdle, the boot replan) is the same rule asked from a phone.
 */
class DawnRingTest {

    private val fajr = 1_800_000_000_000L
    private val sunrise = fajr + 90 * 60 * 1000L

    @Test
    fun aRingIsTwoMinutesAwayWhileTheMorningIsUnproved() {
        assertEquals(fajr + DawnRing.STEP_MS, DawnRing.nextRingAt(fajr, sunrise, proved = false, enabled = true))
        assertTrue(DawnRing.shouldRing(fajr + DawnRing.STEP_MS, sunrise, proved = false, enabled = true))
        // And it is a chain, not a single repeat: the ring two minutes later arms the one after it.
        val second = fajr + DawnRing.STEP_MS
        assertEquals(second + DawnRing.STEP_MS, DawnRing.nextRingAt(second, sunrise, proved = false, enabled = true))
    }

    @Test
    fun aProvedMorningRingsNoMore() {
        assertNull(DawnRing.nextRingAt(fajr + 10 * 60 * 1000L, sunrise, proved = true, enabled = true))
        assertFalse(DawnRing.shouldRing(fajr + 10 * 60 * 1000L, sunrise, proved = true, enabled = true))
    }

    @Test
    fun theRingsStopAtSunrise() {
        // A step that would land exactly on sunrise is not armed, and a ring that lands on or after it is silent.
        assertNull(DawnRing.nextRingAt(sunrise - DawnRing.STEP_MS, sunrise, proved = false, enabled = true))
        assertFalse(DawnRing.shouldRing(sunrise, sunrise, proved = false, enabled = true))
        assertFalse(DawnRing.shouldRing(sunrise + 60_000L, sunrise, proved = false, enabled = true))
        // The last ring before sunrise still rings.
        assertTrue(DawnRing.shouldRing(sunrise - 1, sunrise, proved = false, enabled = true))
    }

    @Test
    fun anAlarmThatIsOffArmsNothing() {
        assertNull(DawnRing.nextRingAt(fajr, sunrise, proved = false, enabled = false))
        assertFalse(DawnRing.shouldRing(fajr + DawnRing.STEP_MS, sunrise, proved = false, enabled = false))
    }
}
