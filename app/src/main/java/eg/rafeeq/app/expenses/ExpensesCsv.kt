package eg.rafeeq.app.expenses

import java.util.Locale

/**
 * Port of src/utils/csvCell.js and src/utils/expensesCsv.js: the CSV is built on the device,
 * Latin digits, UTF-8 BOM so Excel reads the Arabic category labels, and cells that start
 * with = + @ - are prefixed with an apostrophe so a note cannot turn into a formula.
 */
object ExpensesCsv {
    private val FORMULA_GUARD = Regex("^[\\u0000-\\u0020\\uFEFF]*[=+@-]|^[\\t\\r\\n]")

    fun csvCell(value: Any?): String {
        var text = when (value) {
            null -> ""
            is Double -> if (value == Math.floor(value) && !value.isInfinite()) value.toLong().toString() else value.toString()
            else -> value.toString()
        }
        if (value is String && FORMULA_GUARD.containsMatchIn(text)) text = "'" + text
        return "\"" + text.replace("\"", "\"\"") + "\""
    }

    fun expensesToCsv(rows: List<ExpensesLog.Expense>): String {
        val head = listOf("date", "category", "amount_egp", "note").joinToString(",") { csvCell(it) }
        val body = rows
            // Income rows are not expenses; exporting them as spending invents money out.
            .filter { it.amount.isFinite() && it.kind != "income" }
            .sortedWith(compareBy<ExpensesLog.Expense> { it.date }.thenBy { it.createdAt })
            .map { r ->
                listOf(
                    csvCell(r.date),
                    csvCell(
                        if (ExpensesLog.isCustomCategory(r.category) && !r.categoryLabel.isNullOrBlank()) r.categoryLabel
                        else ExpensesLog.catOf(r.category).label
                    ),
                    String.format(Locale.US, "%.2f", r.amount),
                    csvCell(r.note)
                ).joinToString(",")
            }
        return "\uFEFF" + (listOf(head) + body).joinToString("\r\n") + "\r\n"
    }
}
