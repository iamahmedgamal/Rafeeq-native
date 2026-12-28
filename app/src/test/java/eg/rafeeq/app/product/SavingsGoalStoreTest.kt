package eg.rafeeq.app.product

import org.junit.Assert.*
import org.junit.Test

class SavingsGoalStoreTest {
    @Test fun roundTrips() {
        val g = SavingsGoalStore.Goal(12000.0, 500.5, 1000.0)
        assertEquals(g, SavingsGoalStore.parse(SavingsGoalStore.encode(g)))
    }
    @Test fun unreadableIsNoGoalNotAZeroGoal() {
        for (bad in listOf(null, "", "1;2", "a;b;c", "0;0;0", "-5;1;1", "NaN;1;1", "10;-1;1")) assertNull(bad, SavingsGoalStore.parse(bad))
    }
}
