package eg.rafeeq.app.widget

import eg.rafeeq.app.expenses.ExpensesKeyValue
import eg.rafeeq.app.expenses.ExpensesLog
import eg.rafeeq.app.i18n.Strings
import org.junit.Assert.*
import org.junit.After
import org.junit.Before
import org.junit.Test
import java.time.Instant

class ExpensesWidgetReadStateTest {
    private val now = Instant.parse("2026-12-25T10:00:00Z")
    private val originalLanguage = Strings.lang
    private class Memory(raw: String? = null, private val fail: Boolean = false) : ExpensesKeyValue {
        private val values = mutableMapOf(ExpensesLog.LEGACY_MIGRATED_KEY to "1")
        init { if (raw != null) values[ExpensesLog.EXPENSES_KEY] = raw }
        override fun get(key: String): String? {
            if (fail && key == ExpensesLog.EXPENSES_KEY) error("unreadable")
            return values[key]
        }
        override fun set(key: String, value: String) { values[key] = value }
        override fun remove(key: String) { values.remove(key) }
    }
    @Before fun arabic() { Strings.lang = "ar" }
    @After fun restoreLanguage() { Strings.lang = originalLanguage }

    @Test fun quickAddDistinguishesOverLimitFromZero() {
        fun errorFor(amount: String) = quickAmountError(
            ExpensesLog.makeExpense(amount, "food", "", "2026-12-25", now).error
        )
        assertEquals("المبلغ كبير قوي. راجعه تاني.", errorFor("10000001"))
        assertEquals("اكتب مبلغ صح أكبر من صفر", errorFor("0"))
        Strings.lang = "en"
        assertEquals("That amount is very large. Please check it again.", errorFor("10000001"))
    }

    @Test fun missingStoreIsStillAnHonestEmptyPeriod() {
        val data = ExpensesLog.expensesWidgetData(Memory(), now)
        assertEquals("0", data["expSpentNum"])
        assertTrue(data.getValue("expSub").contains("لسه مفيش مصروفات"))
    }
    @Test fun validEmptyArrayIsStillAnHonestEmptyPeriod() {
        val data = ExpensesLog.expensesWidgetData(Memory("[]"), now)
        assertEquals("0", data["expSpentNum"])
        assertEquals("0", data["expTodayNum"])
    }
    @Test fun invalidShapeReportsReadFailureNotEmptyOrZero() {
        val raw = "{\"unexpected\":true}"
        val store = Memory(raw)
        assertEquals(mapOf("expMain" to "تعذر قراءة المصروفات"), ExpensesLog.expensesWidgetData(store, now))
        assertEquals(raw, store.get(ExpensesLog.EXPENSES_KEY))
    }
    @Test fun storeReadExceptionReportsReadFailureInEnglishToo() {
        Strings.lang = "en"
        assertEquals(mapOf("expMain" to "Couldn't read your expenses"), ExpensesLog.expensesWidgetData(Memory(fail = true), now))
    }
    @Test fun realExpenseStillUsesTheExistingTotals() {
        val store = Memory("[]")
        val entry = ExpensesLog.makeExpense("25.50", "food", "", "2026-12-25", now).entry!!
        assertTrue(ExpensesLog.saveExpenses(listOf(entry), store))
        val data = ExpensesLog.expensesWidgetData(store, now)
        assertEquals("25.5", data["expSpentNum"])
        assertEquals("25.5", data["expTodayNum"])
    }
}
