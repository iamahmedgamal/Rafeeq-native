package eg.rafeeq.app.expenses

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Port of src/utils/budgetTotals.js: defensive parsing of typed amounts (Latin or Arabic
 * digits, commas, the Arabic decimal separator) and the household budget totals.
 */
object BudgetTotals {
    private const val ARABIC_DIGITS = "٠١٢٣٤٥٦٧٨٩"
    val CAIRO: ZoneId = ZoneId.of("Africa/Cairo")

    fun cents(value: Double): Double = Math.round(value * 100) / 100.0

    /** Accepts numbers and typed strings such as "1,200", "١٢٠٠" or "12٫5". Anything else is NaN. */
    fun parseAmount(value: Any?): Double {
        if (value is Number) return value.toDouble()
        if (value !is String) return Double.NaN
        var text = value.trim()
        val mapped = StringBuilder()
        for (ch in text) {
            val index = ARABIC_DIGITS.indexOf(ch)
            if (index >= 0) mapped.append(('0' + index)) else mapped.append(ch)
        }
        text = mapped.toString().replace(Regex("[٬,\\s]"), "").replace("٫", ".")
        return if (Regex("^\\d+(\\.\\d+)?$").matches(text)) text.toDouble() else Double.NaN
    }

    fun sumSmartExpenses(expenses: List<Map<String, Any?>>?): Double {
        if (expenses == null) return 0.0
        var sum = 0.0
        for (item in expenses) {
            val amount = parseAmount(item["amount"])
            if (amount.isFinite() && amount > 0) sum = cents(sum + amount)
        }
        return sum
    }

    /** Supports the current transit logger schema and the legacy fare field. */
    fun sumTransitExpenses(entries: List<Map<String, Any?>>?): Double {
        if (entries == null) return 0.0
        var sum = 0.0
        for (entry in entries) {
            val amount = parseAmount(entry["cost"] ?: entry["fare"])
            if (amount.isFinite() && amount > 0) sum = cents(sum + amount)
        }
        return sum
    }

    /** yyyy-mm of the Cairo month that contains [now], or "" when the input is not a date. */
    fun budgetPeriod(now: Instant?): String {
        if (now == null) return ""
        val date = LocalDate.ofInstant(now, CAIRO)
        return "${date.year}-${date.monthValue.toString().padStart(2, '0')}"
    }

    data class MonthBudget(
        val rows: List<Map<String, Any?>>,
        val spending: Double,
        val income: Double,
        val transit: Double
    )

    fun monthBudget(
        entries: List<Map<String, Any?>>?,
        trips: List<Map<String, Any?>>?,
        month: String
    ): MonthBudget {
        val rows = (entries ?: emptyList()).filter { item ->
            val date = item["date"] as? String
            date != null && date.take(7) == month
        }
        val incomes = rows.filter { it["kind"] == "income" }
        val expenses = rows.filter { it["kind"] != "income" }
        val transit = (trips ?: emptyList()).filter { item ->
            val at = item["at"]
            when (at) {
                is String -> budgetPeriod(runCatching { Instant.parse(at) }.getOrNull()) == month
                // A corrupt legacy stamp outside Instant's range is not this month;
                // it must not crash the whole budget panel.
                is Number -> runCatching { budgetPeriod(Instant.ofEpochMilli(at.toLong())) }.getOrNull() == month
                else -> false
            }
        }
        val transitTotal = sumTransitExpenses(transit)
        return MonthBudget(rows, cents(sumSmartExpenses(expenses) + transitTotal), sumSmartExpenses(incomes), transitTotal)
    }
}
