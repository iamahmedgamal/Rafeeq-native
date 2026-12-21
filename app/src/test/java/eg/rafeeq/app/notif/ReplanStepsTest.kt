package eg.rafeeq.app.notif

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * One half of a re-plan pass must not be able to take the other half down.
 *
 * The bug this pins (21 Dec 2026, 2.12.0 build 462): the advice reminders were planned *before* a single prayer
 * alarm was set, and the caller wrapped the whole pass in `catch (e: Exception) { }`. One exception in the advice
 * plan therefore cost the five prayer alarms of the whole week, at every launch, boot and six-hourly refill — and
 * nothing on the phone or in the app said the app had stopped calling to prayer. [ReplanSteps] is the seam that
 * makes each half's failure a recorded fact instead of an exception.
 */
class ReplanStepsTest {

    @Test fun aStepThatWorksKeepsItsValueAndSaysNothing() {
        val a = ReplanSteps.attempt { 35 }
        assertEquals(35, a.value ?: -1)
        assertEquals("", a.failure)
        assertTrue(a.ok)
    }

    @Test fun aStepThatThrowsIsReportedAndNeverRethrown() {
        val a = ReplanSteps.attempt<Int> { throw IllegalStateException("no alarm service") }
        assertNull(a.value)
        assertEquals("IllegalStateException: no alarm service", a.failure)
        assertFalse(a.ok)
    }

    @Test fun theReasonNamesTheExceptionAndStaysOneLine() {
        val long = ReplanSteps.reason(IllegalArgumentException("  a   message \n that runs on and on " + "x".repeat(200)))
        assertTrue(long.startsWith("IllegalArgumentException: a message that runs on and on"))
        // One line in «تنبيهات الصلاة»: the name plus at most sixty characters of message.
        assertEquals("IllegalArgumentException: ".length + 60, long.length)
        // An exception with no message is still named, never blank.
        assertEquals("NullPointerException", ReplanSteps.reason(NullPointerException()))
    }

    /**
     * The real order: the prayer alarms are set first, then the advice reminders are attempted. A throwing advice
     * step leaves the prayer result exactly as it was.
     */
    @Test fun aFailureInTheAdviceHalfDoesNotUndoThePrayerAlarms() {
        var prayerAlarmsSet = 0
        val prayerFailure = ReplanSteps.run { prayerAlarmsSet = 35 }
        val adviceFailure = ReplanSteps.run { throw IllegalStateException("bad template") }
        assertEquals(35, prayerAlarmsSet)
        assertEquals("", prayerFailure)
        assertTrue(adviceFailure.startsWith("IllegalStateException"))
    }

    /**
     * An empty plan must not cancel what is already armed. The reported failure was exactly a cancel with nothing
     * put back; a second way to reach it would be a stale cache making the plan empty, wiping a window that was
     * still fine. Only "every prayer switched off" may cancel.
     */
    @Test fun anEmptyPlanOnlyCancelsWhenThePersonSwitchedEveryPrayerOff() {
        assertFalse(ReplanSteps.canSchedule(planned = 0, allPrayersOff = false))
        assertTrue(ReplanSteps.canSchedule(planned = 0, allPrayersOff = true))
        assertTrue(ReplanSteps.canSchedule(planned = 35, allPrayersOff = false))
        assertTrue(ReplanSteps.canSchedule(planned = 5, allPrayersOff = true))
    }
}
