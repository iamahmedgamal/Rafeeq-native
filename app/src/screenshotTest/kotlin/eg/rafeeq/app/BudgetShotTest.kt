package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.Modifier
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.expenses.ExpensesLog
import eg.rafeeq.app.expenses.ui.ExpensesScreen
import eg.rafeeq.app.lanes.KvExpenses
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test
import java.time.Instant

/** Sample expenses and the monthly limit live in this test only. */
class BudgetShotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 2400))
    private val day = Instant.parse("2026-12-04T10:00:00Z")
    private fun services(): AppServices {
        val kv = KvExpenses(MemoryStore())
        ExpensesLog.saveExpenses(listOf(
            ExpensesLog.Expense("e1", 180.0, "food", "غدا بره", "2026-12-01", 1764576000L),
            ExpensesLog.Expense("e2", 45.0, "transport", "مترو", "2026-12-02", 1764662400L),
            ExpensesLog.Expense("e3", 1200.0, "home", "فاتورة الكهرباء", "2026-12-03", 1764748800L),
            ExpensesLog.Expense("e4", 260.0, "health", "دوا برد", "2026-12-04", 1764835200L),
            ExpensesLog.Expense("e5", 90.0, "kids", "كشكول", "2026-12-04", 1764838800L),
            ExpensesLog.Expense("e6", 350.0, "custom_1", "هدية عيد ميلاد", "2026-12-03", 1764749000L),
        ), kv)
        kv.set("rfq_monthly_budget_limit", "2000")
        kv.set(eg.rafeeq.app.expenses.CustomCategories.KEY, eg.rafeeq.app.expenses.CustomCategories.write(listOf(
            eg.rafeeq.app.expenses.CustomCategories.Item("custom_1", "هدايا"),
            eg.rafeeq.app.expenses.CustomCategories.Item("custom_2", "صيانة"),
        )))
        return AppServices(store = kv, clock = { day })
    }
    private fun both(name: String, c: @Composable () -> Unit) {
        paparazzi.snapshot("bg_$name") { RafeeqTheme { Surface(Modifier.fillMaxSize()) { c() } } }
        paparazzi.snapshot("bg_${name}_dark") { RafeeqTheme(theme = "classic", forceDark = true) { Surface(Modifier.fillMaxSize()) { c() } } }
    }
    @Test fun expensesWithLimit() = both("expenses") { ExpensesScreen(services(), eg.rafeeq.app.nav.NavState()) }

    /** The panel itself, drawn at the top of a short screen so the detail is legible in the shot. */
    @Test fun panel() {
        val svc = services()
        val rows = listOf(
            ExpensesLog.Expense("e1", 180.0, "food", "غدا بره", "2026-12-01", 1764576000L),
            ExpensesLog.Expense("e2", 45.0, "transport", "مترو", "2026-12-02", 1764662400L),
            ExpensesLog.Expense("e3", 1200.0, "home", "فاتورة الكهرباء", "2026-12-03", 1764748800L),
            ExpensesLog.Expense("e4", 260.0, "health", "دوا برد", "2026-12-04", 1764835200L),
            ExpensesLog.Expense("e5", 90.0, "kids", "كشكول", "2026-12-04", 1764838800L),
        )
        paparazzi.snapshot("bg_panel") { RafeeqTheme { Surface(Modifier.fillMaxSize()) { androidx.compose.foundation.layout.Box(Modifier.padding(16.dp)) { eg.rafeeq.app.expenses.ui.BudgetPanel(svc, rows, onDelete = {}, onAdd = {}) } } } }
        paparazzi.snapshot("bg_panel_dark") { RafeeqTheme(theme = "classic", forceDark = true) { Surface(Modifier.fillMaxSize()) { androidx.compose.foundation.layout.Box(Modifier.padding(16.dp)) { eg.rafeeq.app.expenses.ui.BudgetPanel(svc, rows, onDelete = {}, onAdd = {}) } } } }
        val low: @Composable () -> Unit = {
            androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().clipToBounds()) {
                androidx.compose.foundation.layout.Box(
                    Modifier.wrapContentHeight(androidx.compose.ui.Alignment.Top, unbounded = true).offset(y = (-560).dp)
                ) { androidx.compose.foundation.layout.Box(Modifier.padding(16.dp)) { eg.rafeeq.app.expenses.ui.BudgetPanel(svc, rows, onDelete = {}, onAdd = {}) } }
            }
        }
        paparazzi.snapshot("bg_panel_low") { RafeeqTheme { Surface(Modifier.fillMaxSize()) { low() } } }
        paparazzi.snapshot("bg_panel_low_dark") { RafeeqTheme(theme = "classic", forceDark = true) { Surface(Modifier.fillMaxSize()) { low() } } }
    }
}
