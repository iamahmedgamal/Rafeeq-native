package eg.rafeeq.app
import eg.rafeeq.app.expenses.ExpensesKeyValue
import eg.rafeeq.app.expenses.ExpensesLog
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
class ExpensesStoreTest {
    private class Mem : ExpensesKeyValue {
        val m = HashMap<String, String>()
        override fun get(key: String) = m[key]
        override fun set(key: String, value: String) { m[key] = value }
        override fun remove(key: String) { m.remove(key) }
    }
    /**
     * Expected strings come from running legacy expensesWidgetData in node (8 storage scenarios), with one
     * deliberate exception: `income-bad` holds rows that cannot be read in full, and the widget now refuses
     * the whole log («تعذر قراءة المصروفات») rather than print a total over rows it had to skip. A wrong
     * number is worse than an honest refusal, so the app differs from the web here on purpose (main, 25 Dec).
     */
    @Test fun matchesLegacyJs() {
        val a = JSONArray(javaClass.getResource("/ex_cases.json")!!.readText())
        for (i in 0 until a.length()) {
            val c = a.getJSONObject(i)
            val kv = Mem()
            kv.m[ExpensesLog.EXPENSES_KEY] = c.getString("rows")
            if (!c.isNull("set")) kv.m[ExpensesLog.EXPENSES_SETTINGS_KEY] = c.getString("set")
            val exp = if (c.isNull("main")) null else c.getString("main")
            assertEquals(c.getString("n"), exp, ExpensesLog.expensesWidgetData(kv, Instant.parse(c.getString("now")))["expMain"])
        }
    }
    @Test fun dailyTotalsUseRealRowsOnly() {
        val rows = listOf(
            ExpensesLog.Expense("a", 100.0, "food", "", "2026-12-13", 1),
            ExpensesLog.Expense("b", 50.0, "food", "", "2026-12-13", 2),
            ExpensesLog.Expense("c", 70.0, "food", "", "2026-12-10", 3),
            ExpensesLog.Expense("d", 999.0, "food", "", "2026-12-13", 4, kind = "income")
        )
        val daily = ExpensesLog.dailyTotals(rows, "2026-12-13")
        assertEquals(7, daily.size)
        assertEquals(150.0, daily.last().total, 0.001)
        assertEquals(70.0, daily[3].total, 0.001)
        assertEquals(0.0, daily.first().total, 0.001)
    }
}
