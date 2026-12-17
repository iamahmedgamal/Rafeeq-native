package eg.rafeeq.app

import eg.rafeeq.app.goals.GoalsStore
import eg.rafeeq.app.i18n.ExpensesChrome
import eg.rafeeq.app.i18n.Strings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Expenses/goals/bills chrome dictionary: clean English, and the goals + bills keys actually resolve. */
class ExpensesChromeTest {
    @Test fun dictionaryIsClean() {
        assertTrue("entries ${ExpensesChrome.en.size}", ExpensesChrome.en.size >= 246)
        val arabic = Regex("[\\u0600-\\u06FF]")
        for ((ar, en) in ExpensesChrome.en) {
            assertTrue("Arabic leaked into English value for: $ar", !arabic.containsMatchIn(en))
            val arPh = Regex("\\{(\\w+)\\}").findAll(ar).map { it.groupValues[1] }.toSet()
            for (m in Regex("\\{(\\w+)\\}").findAll(en)) {
                assertTrue("invented placeholder ${m.value}: $ar", m.groupValues[1] in arPh)
            }
        }
    }

    @Test fun goalsChromeTranslatesAndArabicStaysVerbatim() {
        val before = Strings.lang
        try {
            Strings.lang = "en"
            assertEquals("Your goals", ExpensesChrome.tr("أهدافك"))
            assertEquals("Delete this goal?", ExpensesChrome.tr("تحذف الهدف؟"))
            assertEquals("Personal", ExpensesChrome.tr("شخصي"))
            assertEquals("Due 20/12/2026", ExpensesChrome.tr("الموعد {date}", mapOf("date" to "20/12/2026")))
            assertEquals("1 goal left on your list", GoalsStore.activeLine(1))
            assertEquals("3 goals left on your list", GoalsStore.activeLine(3))
            // Bills calculator chrome (BillsLane + InvoiceEstimate label/unit/reason display).
            assertEquals("Bill calculator", ExpensesChrome.tr("حاسبة الفواتير"))
            assertEquals("Electricity", ExpensesChrome.tr("كهربا"))
            assertEquals("Price per kWh (EGP)", ExpensesChrome.tr("سعر {unit} بالجنيه", mapOf("unit" to ExpensesChrome.tr("كيلوواط ساعة"))))
            assertEquals("The current reading is lower than the previous reading", ExpensesChrome.tr("القراءة الحالية أقل من القراءة السابقة"))
            assertEquals("250.00 EGP", ExpensesChrome.tr("{amount} ج.م", mapOf("amount" to "250.00")))
            Strings.lang = "ar"
            assertEquals("حاسبة الفواتير", ExpensesChrome.tr("حاسبة الفواتير"))
            assertEquals("أهدافك", ExpensesChrome.tr("أهدافك"))
            assertEquals("فاضلك 1 هدف على قائمتك", GoalsStore.activeLine(1))
            assertEquals("فاضلك 3 أهداف على قائمتك", GoalsStore.activeLine(3))
            assertEquals("كل أهدافك الحالية خلصت — برافو عليك", GoalsStore.activeLine(0))
        } finally {
            Strings.lang = before
        }
    }
}
