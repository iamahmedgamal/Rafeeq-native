package eg.rafeeq.app.expenses

import eg.rafeeq.app.storage.KeyValueStore

/**
 * Local-only recurring expenses & subscriptions list (rent, internet, installments, etc.).
 * Kept on-device (no account sync schema change). Each row tracks the last YYYY-MM month it was
 * logged so the user can record it into ExpensesLog with one tap without double-logging.
 */
object RecurringExpensesStore {
    const val KEY = "rfq_recurring_expenses_v1"

    data class Item(
        val id: String,
        val title: String,
        val amount: Double,
        val category: String,
        val dueDay: Int,
        val lastLoggedMonth: String = "",
    ) {
        fun isLoggedFor(monthKey: String): Boolean = lastLoggedMonth == monthKey && monthKey.isNotEmpty()
    }

    fun parse(raw: String?): List<Item> {
        if (raw.isNullOrBlank()) return emptyList()
        return raw.lineSequence().mapNotNull { line ->
            val p = line.split("\t")
            if (p.size < 5) return@mapNotNull null
            val id = p[0].trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val title = p[1].trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
            val amount = p[2].trim().toDoubleOrNull()?.takeIf { it.isFinite() && it > 0.0 } ?: return@mapNotNull null
            val cat = p[3].trim().ifEmpty { "bills" }
            val day = p[4].trim().toIntOrNull()?.coerceIn(1, 31) ?: 1
            val last = p.getOrNull(5)?.trim().orEmpty()
            Item(id, title, amount, cat, day, last)
        }.toList()
    }

    fun encode(items: List<Item>): String = items.joinToString("\n") { item ->
        val safeTitle = item.title.replace("\t", " ").replace("\n", " ").trim()
        listOf(item.id, safeTitle, item.amount.toString(), item.category, item.dueDay.toString(), item.lastLoggedMonth)
            .joinToString("\t")
    }

    fun read(store: KeyValueStore): List<Item> = parse(store.get(KEY))
    fun write(store: KeyValueStore, items: List<Item>) = store.set(KEY, encode(items))

    fun totalMonthly(items: List<Item>): Double = items.sumOf { it.amount }
    fun pendingForMonth(items: List<Item>, monthKey: String): List<Item> = items.filterNot { it.isLoggedFor(monthKey) }
}
