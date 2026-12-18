package eg.rafeeq.app

import eg.rafeeq.app.notif.ScheduleState
import eg.rafeeq.app.storage.MemoryStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The recorded outcome of a re-plan: an empty plan is a failure to schedule, not a success with nothing in it. */
class ScheduleStateTest {
    @Test fun aPlanWithFutureTimesIsScheduled() {
        assertEquals(ScheduleState.S.SCHEDULED, ScheduleState.of(cachedDays = 7, planned = 30))
    }

    @Test fun aPlanWithNoFutureTimesIsNotSuccess() {
        assertEquals(ScheduleState.S.NO_FUTURE, ScheduleState.of(cachedDays = 7, planned = 0))
    }

    @Test fun anEmptyCacheIsItsOwnState() {
        assertEquals(ScheduleState.S.NO_DAYS, ScheduleState.of(cachedDays = 0, planned = 0))
    }

    @Test fun theStateSurvivesInTheStore() {
        val s = MemoryStore()
        assertNull(ScheduleState.read(s))
        ScheduleState.save(s, ScheduleState.S.NO_FUTURE)
        assertEquals(ScheduleState.S.NO_FUTURE, ScheduleState.read(s))
    }

    @Test fun anUnknownStoredValueReadsAsNothing() {
        val s = MemoryStore(mapOf(ScheduleState.KEY to "SOMETHING_ELSE"))
        assertNull(ScheduleState.read(s))
    }
}
