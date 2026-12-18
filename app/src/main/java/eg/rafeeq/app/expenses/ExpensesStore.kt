package eg.rafeeq.app.expenses

import org.json.JSONArray
import java.text.DecimalFormat
import java.text.DecimalFormatSymbols
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import eg.rafeeq.app.i18n.ExpensesChrome

data class ExpenseRow(val id: String, val amount: Double, val category: String, val date: String, val income: Boolean)
data class Period(val start: String, val end: String, val startDay: Int)
data class Summary(val spent: Double, val today: Double, val count: Int)

/** Read side of utils/expensesStore.js (what the home row needs). Writes, edit and the legacy-log merge come with the Expenses screen. */
object ExpensesStore {
    const val KEY = "rfq_expenses_v1"
    const val SETTINGS_KEY = "rfq_expenses_settings_v1"
    private val CATS = setOf("food", "transport", "shopping", "home", "health", "kids", "fun", "other")
    private val KEY_RE = Regex("^(\\d{4})-(\\d{2})-(\\d{2})$")
    private val MONTHS = listOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")
    private fun cents(n: Double) = Math.floor(n * 100 + 0.5) / 100
    private fun pad(n: Int) = n.toString().padStart(2, '0')

    fun cairoDateKey(now: Instant): String = LocalDate.ofInstant(now, ZoneId.of("Africa/Cairo")).toString()
    fun isDateKey(key: String?): Boolean {
        val m = KEY_RE.find(key ?: "") ?: return false
        return try { LocalDate.of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()); true } catch (e: Exception) { false }
    }
    fun clampStartDay(v: Double?): Int = if (v == null || !v.isFinite()) 1 else Math.floor(v).coerceIn(1.0, 28.0).toInt()
    fun periodFor(today: String, startDay: Int = 1): Period? {
        if (!isDateKey(today)) return null
        val sd = clampStartDay(startDay.toDouble())
        var y = today.substring(0, 4).toInt(); var m = today.substring(5, 7).toInt(); val d = today.substring(8, 10).toInt()
        if (d < sd) { m -= 1; if (m == 0) { m = 12; y -= 1 } }
        var ey = y; var em = m + 1
        if (em == 13) { em = 1; ey += 1 }
        return Period("$y-${pad(m)}-${pad(sd)}", "$ey-${pad(em)}-${pad(sd)}", sd)
    }
    /** Rows as they really stand: absent, readable, or unreadable. [parseRows] still gives the list-only answer. */
    fun parseRowsState(json: String?): eg.rafeeq.app.storage.Stored<List<ExpenseRow>> =
        eg.rafeeq.app.storage.StoredRead.parse(json) { raw -> parseRows(raw) }

    fun parseRows(json: String?): List<ExpenseRow> = try {
        val a = JSONArray(json ?: "[]")
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            val id = o.opt("id") as? String ?: return@mapNotNull null
            val amount = (o.opt("amount") as? Number)?.toDouble() ?: return@mapNotNull null
            val date = o.opt("date") as? String
            if (!amount.isFinite() || amount <= 0 || !isDateKey(date)) return@mapNotNull null
            ExpenseRow(id, amount, o.opt("category") as? String ?: "", date!!, o.opt("kind") == "income")
        }
    } catch (e: Exception) { emptyList() }
    fun startDay(settingsJson: String?): Int = try { clampStartDay(org.json.JSONObject(settingsJson ?: "{}").let { if (it.has("startDay")) (it.opt("startDay") as? Number)?.toDouble() ?: it.optString("startDay").toDoubleOrNull() else 1.0 }) } catch (e: Exception) { 1 }

    fun summarize(rows: List<ExpenseRow>, p: Period, today: String): Summary {
        var spent = 0.0; var t = 0.0; var n = 0
        for (r in rows) if (!r.income && r.date >= p.start && r.date < p.end) { spent = cents(spent + r.amount); if (r.date == today) t = cents(t + r.amount); n++ }
        return Summary(spent, t, n)
    }
    fun fmtMoney(n: Double): String = DecimalFormat("#,##0.00", DecimalFormatSymbols(Locale.US)).format(if (n.isFinite()) n else 0.0)
    fun fmtDay(key: String) = if (isDateKey(key)) "${key.substring(8, 10).toInt()} ${ExpensesChrome.tr(MONTHS[key.substring(5, 7).toInt() - 1])}" else ""

    /** expensesWidgetData(...).expMain, or null where the JS returns {}. The home card asks loadExpensesState first,
     *  so an unreadable store states no total instead of «0.00 ج.م». */
    fun homeMain(rowsJson: String?, settingsJson: String?, now: Instant): String? {
        val today = cairoDateKey(now); val p = periodFor(today, startDay(settingsJson)) ?: return null
        return ExpensesChrome.tr("{amount} ج.م", mapOf("amount" to fmtMoney(summarize(parseRows(rowsJson), p, today).spent)))
    }
}
