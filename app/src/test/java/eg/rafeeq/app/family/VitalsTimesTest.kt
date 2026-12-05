package eg.rafeeq.app.family

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * VitalsLog.jsx caps its datetime input at now plus sixty seconds. A picked time past the cap is refused here
 * rather than clamped, so a reading is never stored at a time the user did not choose.
 */
class VitalsTimesTest {

    private val now = 1_765_000_000_000L

    @Test fun aTimeInThePastOrNowIsAllowed() {
        assertTrue(VitalsTimes.isAllowed(now, now))
        assertTrue(VitalsTimes.isAllowed(now - 86_400_000L, now))
    }

    @Test fun theCapIsExactlySixtySeconds() {
        assertTrue(VitalsTimes.isAllowed(now + 60_000L, now))
        assertFalse(VitalsTimes.isAllowed(now + 60_001L, now))
        assertFalse(VitalsTimes.isAllowed(now + 3_600_000L, now))
    }

    @Test fun theNoteStopsAtTheLegacyLimit() {
        assertEquals("", Vitals.noteInput(""))
        assertEquals("بعد المشي", Vitals.noteInput("بعد المشي"))
        val long = "ا".repeat(200)
        assertEquals(120, Vitals.noteInput(long).length)
        assertEquals(120, Vitals.noteInput("ا".repeat(120)).length)
        assertEquals(119, Vitals.noteInput("ا".repeat(119)).length)
    }

    @Test fun nothingPickedMeansNow() {
        assertEquals(now, VitalsTimes.resolve(null, now))
        assertEquals(now - 1L, VitalsTimes.resolve(now - 1L, now))
    }
}
