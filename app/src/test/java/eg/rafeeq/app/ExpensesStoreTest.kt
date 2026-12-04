package eg.rafeeq.app
import eg.rafeeq.app.expenses.ExpensesStore
import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
class ExpensesStoreTest {
    /** Expected strings come from running legacy expensesWidgetData in node (8 storage scenarios, incl. period wrap, clamp, income, bad rows, garbage JSON). */
    @Test fun matchesLegacyJs() {
        val a = JSONArray(javaClass.getResource("/ex_cases.json")!!.readText())
        for (i in 0 until a.length()) {
            val c = a.getJSONObject(i)
            val set = if (c.isNull("set")) null else c.getString("set")
            val exp = if (c.isNull("main")) null else c.getString("main")
            assertEquals(c.getString("n"), exp, ExpensesStore.homeMain(c.getString("rows"), set, Instant.parse(c.getString("now"))))
        }
    }
    @Test fun fmtDay() { assertEquals("5 فبراير", ExpensesStore.fmtDay("2026-02-05")); assertEquals("", ExpensesStore.fmtDay("2026-02-30")) }
}
