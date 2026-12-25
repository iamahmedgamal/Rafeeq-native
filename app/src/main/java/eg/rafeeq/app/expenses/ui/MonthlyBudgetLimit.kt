package eg.rafeeq.app.expenses.ui

import eg.rafeeq.app.expenses.BudgetTotals
import eg.rafeeq.app.storage.KeyValueStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * The stored monthly limit, as one value two parts of the same screen can both see.
 *
 * The header of «مصروفاتك» and the budget panel under it are two composables reading the same number from the key
 * store. The panel writes it through a text field and the header read it with `kv.get` straight in the composition
 * (review item, 25 Dec): a write never made the header recompose, so the person typed a new limit and the number at
 * the top of the screen stayed on the old one. A key-value store has no change notification, so the write publishes
 * here and the header collects it.
 */
object MonthlyBudgetLimit {
    /** The key the budget panel has always used (`BudgetPanel.jsx`). */
    const val KEY = "rfq_monthly_budget_limit"

    private val _value = MutableStateFlow<Double?>(null)

    /** The limit in EGP, or null when none is set (or the stored text is not a positive number). */
    val value: StateFlow<Double?> = _value

    /** Reads the stored value once and publishes it, so a screen that opens later starts from what is on disk. */
    fun read(store: KeyValueStore): Double? {
        val parsed = parse(store.get(KEY))
        _value.value = parsed
        return parsed
    }

    /** Publishes a value the caller has just written, so every reader sees it in the same frame. */
    fun publish(raw: String?) {
        _value.value = parse(raw)
    }

    private fun parse(raw: String?): Double? =
        BudgetTotals.parseAmount(raw?.trim('"')).let { if (it.isNaN() || it <= 0) null else it }
}
