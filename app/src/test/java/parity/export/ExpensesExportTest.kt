package parity.export

import eg.rafeeq.app.expenses.ExpensesExport
import eg.rafeeq.app.expenses.ExpensesLog
import eg.rafeeq.app.expenses.ExpensesReport
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Expenses.jsx:66-77 / utils/expensesCsv.js / utils/expensesReport.js. The export block decides three things
 * before any drawing: the file it hands over, the bytes of the CSV, and the report's rows. Those three are
 * checked here; the PDF page itself is drawn by ExpensesPdf and needs a device.
 */
class ExpensesExportTest {

    private fun row(id: String, amount: Double, date: String, note: String = "", category: String = "food") =
        ExpensesLog.Expense(id = id, amount = amount, category = category, note = note, date = date, createdAt = 1L)

    private val labels = ExpensesExport.Labels(
        title = "تقرير مصروفاتي",
        period = "الفترة: 2026-12-01 إلى 2027-01-01 (النهاية غير شاملة)",
        countAndTotal = "عدد المصروفات: 2 · الإجمالي: 250.00 جنيه",
        diff = "مفيش مصروفات مسجلة في الفترة السابقة للمقارنة",
        byCategory = "حسب الفئة",
        top = "أكبر المصروفات",
        footer = "البيانات من موبايلك بس. التقرير اتجهز على جهازك ومفيش حاجة اترفعت.",
        amountSuffix = ""
    )

    @Test
    fun theFilesAreNamedTheWayTheLegacyNamesThem() {
        assertEquals("rafeeq-expenses-2026-12-19.csv", ExpensesExport.csvFileName("2026-12-19"))
        assertEquals("rafeeq-expenses-report-2026-12-19.pdf", ExpensesExport.pdfFileName("2026-12-19"))
    }

    @Test
    fun theCsvKeepsTheBomAndTheLatinDigitsOfTheRows() {
        val bytes = ExpensesExport.csvBytes(listOf(row("a", 120.5, "2026-12-02", "غدا"), row("b", 30.0, "2026-12-01")))
        assertEquals(0xEF.toByte(), bytes[0])
        assertEquals(0xBB.toByte(), bytes[1])
        assertEquals(0xBF.toByte(), bytes[2])
        val text = String(bytes, Charsets.UTF_8)
        assertTrue(text.contains("\"amount_egp\""))
        assertTrue(text.contains("120.50"))
        // sorted by date, the older row first
        assertTrue(text.indexOf("2026-12-01") < text.indexOf("2026-12-02"))
    }

    @Test
    fun moneyIsTwoDecimalsWithLatinDigits() {
        assertEquals("250.00", ExpensesExport.money(250.0))
        assertEquals("0.50", ExpensesExport.money(0.5))
        assertEquals("1234.00", ExpensesExport.money(1234.0))
    }

    @Test
    fun theReportReadsInTheLegacyOrder() {
        val data = ExpensesReport.ReportData(
            count = 2, total = 250.0, previousTotal = 0.0, previousCount = 0,
            cats = listOf(ExpensesReport.CategoryRow("food", "أكل وشرب", 200.0), ExpensesReport.CategoryRow("bus", "مواصلات", 50.0)),
            top = listOf(row("a", 200.0, "2026-12-02", "غدا"), row("b", 50.0, "2026-12-01"))
        )
        val lines = ExpensesExport.reportLines(data, labels)
        assertEquals(ExpensesExport.Style.TITLE, lines.first().style)
        assertEquals("تقرير مصروفاتي", lines.first().text)
        assertEquals(labels.footer, lines.last().text)
        assertTrue(lines.any { it.style == ExpensesExport.Style.SECTION && it.text == "حسب الفئة" })
        assertTrue(lines.any { it.style == ExpensesExport.Style.SECTION && it.text == "أكبر المصروفات" })
        val food = lines.first { it.text == "أكل وشرب" }
        assertEquals("200.00", food.amount)
        val top = lines.first { it.text.startsWith("2026-12-02") }
        assertTrue("the biggest row keeps its date, category and note", top.text.contains("غدا"))
        assertEquals("200.00", top.amount)
    }

    @Test
    fun anEmptyPeriodPrintsNoSectionButStillTheNote() {
        val data = ExpensesReport.ReportData(0, 0.0, 0.0, 0, emptyList(), emptyList())
        val lines = ExpensesExport.reportLines(data, labels)
        assertFalse(lines.any { it.style == ExpensesExport.Style.SECTION })
        assertEquals(labels.footer, lines.last().text)
        assertEquals(5, lines.size)
    }

    @Test
    fun theBiggestExpensesStopAtFive() {
        val data = ExpensesReport.ReportData(
            count = 7, total = 700.0, previousTotal = 0.0, previousCount = 0,
            cats = emptyList(),
            top = (1..7).map { row("r$it", it * 10.0, "2026-12-0$it") }
        )
        val lines = ExpensesExport.reportLines(data, labels)
        assertEquals(5, lines.count { it.amount != null })
    }
}
