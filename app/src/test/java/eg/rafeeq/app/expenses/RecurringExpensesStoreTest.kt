package eg.rafeeq.app.expenses

import org.junit.Assert.*
import org.junit.Test

class RecurringExpensesStoreTest {
    @Test fun roundTripsAndTracksLoggedMonth() {
        val items = listOf(
            RecurringExpensesStore.Item("r1", "فاتورة النت", 350.0, "bills", 5, "2026-12"),
            RecurringExpensesStore.Item("r2", "الإيجار", 4500.0, "bills", 1, ""),
        )
        val decoded = RecurringExpensesStore.parse(RecurringExpensesStore.encode(items))
        assertEquals(items, decoded)
        assertEquals(4850.0, RecurringExpensesStore.totalMonthly(decoded), 0.01)
        assertEquals(listOf(items[1]), RecurringExpensesStore.pendingForMonth(decoded, "2026-12"))
        assertTrue(decoded[0].isLoggedFor("2026-12"))
        assertFalse(decoded[0].isLoggedFor("2027-01"))
    }

    @Test fun skipsCorruptRowsCleanly() {
        val raw = "bad\trow\n1\tاشتراك\t-5\tbills\t1\t\n2\tقسط\t1000\tbills\t40\t"
        val parsed = RecurringExpensesStore.parse(raw)
        assertEquals(1, parsed.size)
        assertEquals(31, parsed[0].dueDay)
    }

    @Test fun theBillsTravelWithThePerson() {
        // The list is something a person wrote, not a device setting: a new phone that downloaded the settings
        // document has to open Expenses and find the rent there (main, 29 Dec 2026).
        assertEquals(
            eg.rafeeq.app.sync.SyncDocs.SETTINGS,
            eg.rafeeq.app.sync.SyncPayloads.docIdForKey(RecurringExpensesStore.KEY),
        )
    }
}
