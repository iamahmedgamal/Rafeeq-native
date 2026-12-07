package eg.rafeeq.app.lanes

import androidx.compose.runtime.Composable
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.expenses.ExpensesKeyValue
import eg.rafeeq.app.nav.LaneEntry
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.expenses.ui.ExpensesScreen

/** Lane E (expenses). Owned by that lane only. Keep the object name and tabId. */
object ExpensesLane : LaneEntry {
    override val tabId = "expenses"
    @Composable override fun Content(services: AppServices, nav: Nav, route: String?) {
        ExpensesScreen(services, nav)
    }
}

/** Bridges the shared store to the expenses logic (legacy keys: rfq_expenses_v1, rfq_expenses_settings_v1). */
class KvExpenses(private val kv: KeyValueStore) : ExpensesKeyValue, KeyValueStore {
    override fun get(key: String): String? = kv.get(key)
    override fun set(key: String, value: String) { kv.set(key, value) }
    override fun remove(key: String) { kv.remove(key) }
    override fun keys(): Set<String> = kv.keys()
}
