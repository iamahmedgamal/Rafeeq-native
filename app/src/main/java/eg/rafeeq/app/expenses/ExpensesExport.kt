package eg.rafeeq.app.expenses

import java.util.Locale

/**
 * The two exports the legacy Expenses screen offers (Expenses.jsx:66-77, utils/expensesCsv.js and
 * utils/expensesReport.js): a CSV of the rows and the monthly report.
 *
 * This file is pure (no Android types) so the file names, the CSV bytes and the report's rows are
 * decided — and can be unit-tested — on the JVM. Drawing the report onto a PDF page stays with
 * [ExpensesPdf]; the wording is the legacy report's own sentences, translated by the screen.
 */
object ExpensesExport {

    const val CSV_MIME = "text/csv"
    const val PDF_MIME = "application/pdf"

    /** Legacy: rafeeq-expenses-<todayKey>.csv. */
    fun csvFileName(todayKey: String): String = "rafeeq-expenses-$todayKey.csv"

    /** Same stem as the CSV, a distinct name so the two files never overwrite each other in the share cache. */
    fun pdfFileName(todayKey: String): String = "rafeeq-expenses-report-$todayKey.pdf"

    /** UTF-8 with the BOM ExpensesCsv already writes, as bytes for FileExportIo.share. */
    fun csvBytes(rows: List<ExpensesLog.Expense>): ByteArray = ExpensesCsv.expensesToCsv(rows).toByteArray(Charsets.UTF_8)

    /** Latin digits, fixed two decimals — the same rule the CSV and the budget panel use. */
    fun money(value: Double): String = String.format(Locale.US, "%.2f", value)

    enum class Style { TITLE, SECTION, BOLD, BODY, MUTED }

    /**
     * One drawn line. [amount] is set for the rows that carry a figure on the far side of the page
     * (category totals and the biggest expenses), so the PDF draws label and amount at the two margins.
     */
    data class Line(val text: String, val style: Style, val amount: String? = null)

    /** The sentences the report needs, already translated and numbered by the screen. */
    data class Labels(
        val title: String,
        val period: String,
        val countAndTotal: String,
        val diff: String,
        val byCategory: String,
        val top: String,
        val footer: String,
        val amountSuffix: String,
    )

    /**
     * The report's content in reading order, exactly the order the legacy page prints: title, period,
     * count with total, the comparison with the period before, the categories, the biggest expenses,
     * then the note that nothing left the device. Empty sections are left out, and the biggest-expenses
     * list never grows past the five [ExpensesReport] keeps.
     */
    fun reportLines(data: ExpensesReport.ReportData, labels: Labels): List<Line> {
        val out = mutableListOf<Line>()
        out += Line(labels.title, Style.TITLE)
        out += Line(labels.period, Style.MUTED)
        out += Line(labels.countAndTotal, Style.BOLD)
        out += Line(labels.diff, Style.MUTED)
        if (data.cats.isNotEmpty()) {
            out += Line(labels.byCategory, Style.SECTION)
            for (c in data.cats) out += Line(c.label, Style.BODY, money(c.total) + labels.amountSuffix)
        }
        if (data.top.isNotEmpty()) {
            out += Line(labels.top, Style.SECTION)
            for (r in data.top.take(5)) {
                val cat = ExpensesLog.catOf(r.category).label
                val label = r.date + " · " + cat + if (r.note.isNotBlank()) " · " + r.note else ""
                out += Line(label, Style.BODY, money(r.amount) + labels.amountSuffix)
            }
        }
        out += Line(labels.footer, Style.MUTED)
        return out
    }
}
