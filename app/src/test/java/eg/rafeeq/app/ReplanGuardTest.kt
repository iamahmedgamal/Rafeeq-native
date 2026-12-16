package eg.rafeeq.app

import eg.rafeeq.app.notif.ReplanGuard
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The re-plan guard: the first run, a repeat inside the window, a repeat after it, a changed plan, force, a clock jump. */
class ReplanGuardTest {
    private val k = ReplanGuard.key(listOf(9200 to 1_800_000_000_000L), listOf(9300 to 1_800_000_100_000L))

    @Test fun firstRunAlwaysRuns() {
        assertTrue(ReplanGuard.shouldRun(nowMillis = 1_000L, lastRunMillis = 0L, planKey = k, lastKey = k))
    }

    @Test fun samePlanInsideTheWindowIsSkipped() {
        assertFalse(ReplanGuard.shouldRun(nowMillis = 1_030_000L, lastRunMillis = 1_000_000L, planKey = k, lastKey = k))
    }

    @Test fun samePlanAfterTheWindowRunsAgain() {
        assertTrue(ReplanGuard.shouldRun(nowMillis = 1_060_000L, lastRunMillis = 1_000_000L, planKey = k, lastKey = k))
    }

    @Test fun aChangedPlanRunsImmediately() {
        val other = ReplanGuard.key(listOf(9201 to 1_800_000_000_000L), emptyList())
        assertTrue(ReplanGuard.shouldRun(nowMillis = 1_001_000L, lastRunMillis = 1_000_000L, planKey = other, lastKey = k))
    }

    @Test fun forceRunsEvenWhenNothingChanged() {
        assertTrue(ReplanGuard.shouldRun(nowMillis = 1_000_500L, lastRunMillis = 1_000_000L, planKey = k, lastKey = k, force = true))
    }

    @Test fun aClockMovedBackwardsRecomputes() {
        assertTrue(ReplanGuard.shouldRun(nowMillis = 900_000L, lastRunMillis = 1_000_000L, planKey = k, lastKey = k))
    }

    @Test fun theKeyFollowsTheInstantsNotJustTheIds() {
        val a = ReplanGuard.key(listOf(9200 to 5L), emptyList())
        val b = ReplanGuard.key(listOf(9200 to 6L), emptyList())
        assertEquals(a, ReplanGuard.key(listOf(9200 to 5L), emptyList()))
        assertTrue(a != b)
    }

    @Test fun prayerAndAdviceBlocksCannotCollide() {
        val prayerOnly = ReplanGuard.key(listOf(9300 to 5L), emptyList())
        val adviceOnly = ReplanGuard.key(emptyList(), listOf(9300 to 5L))
        assertTrue(prayerOnly != adviceOnly)
    }

    @Test fun aSilentOrRecordingChangeIsAChangedPlan() {
        val audible = ReplanGuard.key(listOf(9200 to 5L), emptyList(), extra = "false:adhan.ogg|true|default")
        val silent = ReplanGuard.key(listOf(9200 to 5L), emptyList(), extra = "true:|true|default")
        assertTrue(audible != silent)
        assertTrue(ReplanGuard.shouldRun(nowMillis = 1_001_000L, lastRunMillis = 1_000_000L, planKey = silent, lastKey = audible))
    }
}
