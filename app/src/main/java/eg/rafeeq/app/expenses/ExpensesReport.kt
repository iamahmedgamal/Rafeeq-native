package eg.rafeeq.app.expenses

/**
 * Port of the data side of src/utils/expensesReport.js: the monthly report compares the
 * current period with the one before it and lists the categories and the five biggest rows.
 * The printable HTML shell stays with the screens.
 */
object ExpensesReport {
    data class ReportData(
        val count: Int,
        val total: Double,
        val previousTotal: Double,
        val previousCount: Int,
        val cats: List<CategoryRow>,
        val top: List<ExpensesLog.Expense>
    )

    data class CategoryRow(val id: String, val label: String, val total: Double)

    fun previousPeriod(period: ExpensesLog.Period?): ExpensesLog.Period? {
        if (period == null) return null
        val parts = period.start.split("-").map { it.toInt() }
        val y = parts[0]
        val m = parts[1]
        val d = parts[2]
        val pm = if (m == 1) 12 else m - 1
        val py = if (m == 1) y - 1 else y
        val p = { n: Int -> n.toString().padStart(2, '0') }
        return ExpensesLog.Period("$py-${p(pm)}-${p(d)}", period.start, d)
    }

    fun expensesReportData(rows: List<ExpensesLog.Expense>?, period: ExpensesLog.Period?): ReportData {
        val all = (rows ?: emptyList()).filter { it.amount.isFinite() && it.kind != "income" }
        val now = all.filter { ExpensesLog.inPeriod(it.date, period) }
        val prev = all.filter { ExpensesLog.inPeriod(it.date, previousPeriod(period)) }
        val byCat = LinkedHashMap<String, CategoryRow>()
        for (r in now) {
            // A custom category keeps its own row and label instead of dissolving into «أخرى».
            val custom = ExpensesLog.isCustomCategory(r.category)
            val id = if (custom) r.category else ExpensesLog.catOf(r.category).id
            val label = if (custom && !r.categoryLabel.isNullOrBlank()) r.categoryLabel!!
                else ExpensesLog.catOf(r.category).label
            val existing = byCat[id]
            byCat[id] = CategoryRow(id, existing?.label ?: label, (existing?.total ?: 0.0) + r.amount)
        }
        val cats = byCat.values.sortedByDescending { it.total }
        val top = now.sortedByDescending { it.amount }.take(5)
        return ReportData(now.size, now.sumOf { it.amount }, prev.sumOf { it.amount }, prev.size, cats, top)
    }
}
