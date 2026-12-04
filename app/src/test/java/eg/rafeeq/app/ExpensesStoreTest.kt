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
    /** Expected strings come from running legacy expensesWidgetData in node (8 storage scenarios). */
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
}
