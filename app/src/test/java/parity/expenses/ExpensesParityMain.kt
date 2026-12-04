package parity.expenses

import eg.rafeeq.app.expenses.BudgetTotals
import eg.rafeeq.app.expenses.ExpensesCsv
import eg.rafeeq.app.expenses.ExpensesReport
import eg.rafeeq.app.expenses.ExpensesLog
import eg.rafeeq.app.expenses.Json
import java.io.File
import java.time.Instant

/** Runs the Kotlin expenses/budget port over the legacy case list and writes out/kt.json. */
private val results = LinkedHashMap<String, String>()
private val counters = HashMap<String, Int>()

private fun emit(family: String, value: String?) {
    val index = counters.getOrDefault(family, 0)
    results["$family#$index"] = value ?: "null"
    counters[family] = index + 1
}

/** JS String(number): whole numbers print without a decimal part. */
private fun num(v: Double): String {
    if (v.isNaN()) return "NaN"
    if (v == Double.POSITIVE_INFINITY) return "Infinity"
    if (v == Double.NEGATIVE_INFINITY) return "-Infinity"
    if (v == Math.floor(v) && Math.abs(v) < 1e15) return v.toLong().toString()
    return v.toString()
}

private class StoreMap(seed: Map<String, String> = emptyMap()) : eg.rafeeq.app.expenses.ExpensesKeyValue {
    val map = LinkedHashMap<String, String>(seed)
    override fun get(key: String): String? = map[key]
    override fun set(key: String, value: String) { map[key] = value }
    override fun remove(key: String) { map.remove(key) }
}

private fun rowsFrom(json: String?): List<ExpensesLog.Expense> =
    (Json.asArray(Json.parse(json ?: "[]")) ?: emptyList())
        .mapNotNull { Json.asObject(it)?.let(ExpensesLog::fromJson) }

private fun rowsSig(rows: List<ExpensesLog.Expense>): String =
    rows.joinToString(";") { "${it.id}:${num(it.amount)}:${it.category}:${it.note}:${it.date}" }

private fun seedMap(json: String?): Map<String, String> {
    val obj = Json.asObject(Json.parse(json ?: "{}")) ?: return emptyMap()
    return obj.entries.associate { it.key to (it.value?.toString() ?: "") }
}

/** Every case, computed by the Kotlin port. Reused by the CLI below and by ExpensesParityTest. */
fun buildResults(): Map<String, String> {
    results.clear()
    counters.clear()

    ExpensesCases.parseAmount.forEach { c ->
        val input = c[0]
        val value = if (input.startsWith("#")) input.substring(1).toDoubleOrNull() ?: Double.NaN else input
        emit("parseAmount", num(BudgetTotals.parseAmount(value)))
    }
    ExpensesCases.sumSmartExpenses.forEach { c ->
        val rows = (Json.asArray(Json.parse(c[0])) ?: emptyList()).mapNotNull { Json.asObject(it) }
        emit("sumSmartExpenses", num(BudgetTotals.sumSmartExpenses(rows)))
    }
    ExpensesCases.sumTransitExpenses.forEach { c ->
        val rows = (Json.asArray(Json.parse(c[0])) ?: emptyList()).mapNotNull { Json.asObject(it) }
        emit("sumTransitExpenses", num(BudgetTotals.sumTransitExpenses(rows)))
    }
    ExpensesCases.budgetPeriod.forEach { c ->
        emit("budgetPeriod", BudgetTotals.budgetPeriod(Instant.ofEpochMilli(c[0].toLong())))
    }
    ExpensesCases.monthBudget.forEach { c ->
        val entries = (Json.asArray(Json.parse(c[0])) ?: emptyList()).mapNotNull { Json.asObject(it) }
        val trips = (Json.asArray(Json.parse(c[1])) ?: emptyList()).mapNotNull { Json.asObject(it) }
        val got = BudgetTotals.monthBudget(entries, trips, c[2])
        emit("monthBudget", "${num(got.spending)}|${num(got.income)}|${num(got.transit)}|${got.rows.size}")
    }
    ExpensesCases.cairoDateKey.forEach { c ->
        emit("cairoDateKey", ExpensesLog.cairoDateKey(Instant.ofEpochMilli(c[0].toLong())))
    }
    ExpensesCases.isDateKey.forEach { c -> emit("isDateKey", ExpensesLog.isDateKey(c[0]).toString()) }
    ExpensesCases.clampStartDay.forEach { c ->
        val input = if (c[0].isEmpty()) null else c[0]
        emit("clampStartDay", ExpensesLog.clampStartDay(input).toString())
    }
    ExpensesCases.periodFor.forEach { c ->
        val p = ExpensesLog.periodFor(c[0], c[1].toInt())
        emit("periodFor", p?.let { "${it.start}|${it.end}|${it.startDay}" })
    }
    ExpensesCases.inPeriod.forEach { c ->
        val p = ExpensesLog.periodFor(c[0], c[1].toInt())
        emit("inPeriod", ExpensesLog.inPeriod(c[0], p).toString())
    }
    ExpensesCases.inPeriodRaw.forEach { c ->
        emit("inPeriodRaw", ExpensesLog.inPeriod(c[0], ExpensesLog.Period(c[1], c[2], 5)).toString())
    }
    ExpensesCases.makeExpense.forEach { c ->
        val input = Json.asObject(Json.parse(c[0])) ?: emptyMap()
        val now = Instant.ofEpochMilli(c[1].toLong())
        val got = ExpensesLog.makeExpense(
            amount = input["amount"], category = Json.string(input["category"]),
            note = Json.string(input["note"]), date = Json.string(input["date"]),
            now = now, idFactory = { millis -> "fixed_$millis" }
        )
        emit("makeExpense", if (got.ok) {
            val e = got.entry!!
            "ok||${num(e.amount)}:${e.category}:${e.note}:${e.date}:${e.createdAt}"
        } else "fail|${got.error}|")
    }
    ExpensesCases.updateExpense.forEach { c ->
        val rows = rowsFrom(c[0])
        val patch = Json.asObject(Json.parse(c[2])) ?: emptyMap()
        val got = ExpensesLog.updateExpense(
            rows, c[1], patch["amount"], Json.string(patch["category"]),
            Json.string(patch["note"]), Json.string(patch["date"])
        )
        emit("updateExpense", if (got.ok) "ok||${rowsSig(got.rows!!)}" else "fail|${got.error}|")
    }
    ExpensesCases.sortExpenses.forEach { c ->
        emit("sortExpenses", rowsSig(ExpensesLog.sortExpenses(rowsFrom(c[0]))))
    }
    ExpensesCases.summarize.forEach { c ->
        val rows = rowsFrom(c[0])
        val period = ExpensesLog.Period(c[1], c[2], 1)
        val s = ExpensesLog.summarize(rows, period, c[3])
        emit("summarize",
            "${num(s.spent)}|${num(s.today)}|${s.count}|" +
                s.cats.joinToString(",") { "${it.id}:${num(it.total)}" } + "|" + rowsSig(s.rows))
    }
    ExpensesCases.fmtMoney.forEach { c -> emit("fmtMoney", ExpensesLog.fmtMoney(c[0].toDoubleOrNull() ?: 0.0)) }
    ExpensesCases.fmtDay.forEach { c -> emit("fmtDay", ExpensesLog.fmtDay(c[0])) }
    ExpensesCases.expensesWidgetData.forEach { c ->
        val store = StoreMap(seedMap(c[0]))
        val data = ExpensesLog.expensesWidgetData(store, Instant.ofEpochMilli(c[1].toLong()))
        emit("expensesWidgetData", data.keys.sorted().joinToString(";") { "${it}=${data[it]}" })
    }
    ExpensesCases.migrateLegacy.forEach { c ->
        val store = StoreMap(seedMap(c[0]))
        val now = Instant.ofEpochMilli(c[1].toLong())
        val added = ExpensesLog.migrateLegacyExpenses(store, now)
        val after = ExpensesLog.loadExpenses(store, now)
        emit("migrateLegacy", "$added|${rowsSig(after)}")
    }
    ExpensesCases.expensesToCsv.forEach { c -> emit("expensesToCsv", ExpensesCsv.expensesToCsv(rowsFrom(c[0]))) }
    ExpensesCases.csvCell.forEach { c -> emit("csvCell", ExpensesCsv.csvCell(c[0])) }
    ExpensesCases.previousPeriod.forEach { c ->
        val prev = ExpensesReport.previousPeriod(ExpensesLog.Period(c[0], c[1], 5))!!
        emit("previousPeriod", "${prev.start}|${prev.end}")
    }
    ExpensesCases.reportData.forEach { c ->
        val rows = rowsFrom(c[0])
        val data = ExpensesReport.expensesReportData(rows, ExpensesLog.Period(c[1], c[2], 5))
        emit("reportData",
            "${data.count}|${num(data.total)}|${num(data.previousTotal)}|${data.previousCount}|" +
                data.cats.joinToString(",") { "${it.id}:${num(it.total)}" } + "|" +
                data.top.joinToString(",") { "${it.id}:${num(it.amount)}" })
    }

    return results
}

fun main(args: Array<String>) {
    val outDir = File(if (args.isNotEmpty()) args[0] else "native/parity/expenses/out")
    outDir.mkdirs()
    val results = buildResults()
    File(outDir, "kt.json").writeText(jsonOf(results))
    println("kotlin: ${results.size} cases -> ${File(outDir, "kt.json").path}")
}

private fun jsonOf(map: Map<String, String>): String =
    map.entries.joinToString(",", "{", "}") { (k, v) -> "\"${esc(k)}\":\"${esc(v)}\"" }

private fun esc(s: String): String = s
    .replace("\\", "\\\\")
    .replace("\"", "\\\"")
    .replace("\n", "\\n")
    .replace("\r", "\\r")
    .replace("\t", "\\t")
