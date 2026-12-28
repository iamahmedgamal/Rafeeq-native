package eg.rafeeq.app.goals

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class GoalSnapshotReviewTest {
    @Test fun retainedScreenRejectsRemoteAddEditAndDelete() {
        val a = GoalsStore.Goal("a", "A", "other", "", false, 1L, null)
        val shown = listOf(a)
        assertTrue(GoalsStore.matchesSnapshot(shown, listOf(a.copy())))
        assertFalse(GoalsStore.matchesSnapshot(shown, shown + a.copy(id = "b")))
        assertFalse(GoalsStore.matchesSnapshot(shown, listOf(a.copy(done = true))))
        assertFalse(GoalsStore.matchesSnapshot(shown, emptyList()))
    }
}
