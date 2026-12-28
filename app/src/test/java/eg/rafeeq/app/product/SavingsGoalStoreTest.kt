package eg.rafeeq.app.product

import org.junit.Assert.*
import org.junit.Test

class SavingsGoalStoreTest {

    @Test fun roundTrips() {
        val g = SavingsGoalStore.Goal(12000.0, 500.5, 1000.0, 1_700_000_000_000L)
        assertEquals(g, SavingsGoalStore.parse(SavingsGoalStore.encode(g)))
    }

    /** A value written before the createdAt existed still opens: the shape grew, nothing moved. */
    @Test fun aThreeFieldValueFromAnOlderBuildStillParses() {
        assertEquals(SavingsGoalStore.Goal(9000.0, 100.0, 300.0, 0L), SavingsGoalStore.parse("9000;100;300"))
    }

    @Test fun unreadableIsNoGoalNotAZeroGoal() {
        for (bad in listOf(null, "", "1;2", "a;b;c", "0;0;0", "-5;1;1", "NaN;1;1", "10;-1;1", "10;1;1;-5", "10;1;1;x")) {
            assertNull(bad, SavingsGoalStore.parse(bad))
        }
    }

    @Test fun anEmptyStoreHasNoGoal() {
        assertNull(SavingsGoalStore.read(eg.rafeeq.app.storage.MemoryStore()))
    }

    @Test fun clearLeavesNoGoalBehind() {
        val store = eg.rafeeq.app.storage.MemoryStore()
        SavingsGoalStore.write(store, SavingsGoalStore.Goal(1000.0, 10.0, 50.0, 7L))
        SavingsGoalStore.clear(store)
        assertNull(SavingsGoalStore.read(store))
    }
}
