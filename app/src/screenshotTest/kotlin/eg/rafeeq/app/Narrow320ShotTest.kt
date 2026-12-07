package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.android.resources.Density
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.expenses.CustomCategories
import eg.rafeeq.app.expenses.ExpensesLog
import eg.rafeeq.app.expenses.Json
import eg.rafeeq.app.expenses.ui.ExpensesScreen
import eg.rafeeq.app.goals.GoalsStore
import eg.rafeeq.app.goals.ui.GoalsScreen
import eg.rafeeq.app.lanes.KvExpenses
import eg.rafeeq.app.nav.NavState
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test
import java.time.Instant

/** 320dp pass over the lane screens that have a narrow breakpoint. Sample data only. */
class Narrow320ShotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 640, screenHeight = 1500, density = Density.XHIGH))
    private val day = Instant.parse("2026-12-04T10:00:00Z")
    private fun both(name: String, c: @Composable () -> Unit) {
        paparazzi.snapshot("n320_$name") { RafeeqTheme { Surface(Modifier.fillMaxSize()) { c() } } }
        paparazzi.snapshot("n320_${name}_dark") { RafeeqTheme(theme = "classic", forceDark = true) { Surface(Modifier.fillMaxSize()) { c() } } }
    }
    private fun expenses(): AppServices {
        val kv = KvExpenses(MemoryStore())
        ExpensesLog.saveExpenses(listOf(
            ExpensesLog.Expense("e1", 180.0, "food", "\u063a\u062f\u0627 \u0628\u0631\u0647", "2026-12-01", 1764576000L),
            ExpensesLog.Expense("e3", 1200.0, "home", "\u0641\u0627\u062a\u0648\u0631\u0629 \u0627\u0644\u0643\u0647\u0631\u0628\u0627\u0621", "2026-12-03", 1764748800L),
            ExpensesLog.Expense("e6", 350.0, "custom_1", "\u0647\u062f\u064a\u0629 \u0639\u064a\u062f \u0645\u064a\u0644\u0627\u062f", "2026-12-03", 1764749000L),
        ), kv)
        kv.set("rfq_monthly_budget_limit", "2000")
        kv.set(CustomCategories.KEY, CustomCategories.write(listOf(
            CustomCategories.Item("custom_1", "\u0647\u062f\u0627\u064a\u0627"),
        )))
        return AppServices(store = kv, clock = { day })
    }
    private fun goals(): AppServices {
        val rows = listOf(
            GoalsStore.Goal("g1", "\u0623\u062e\u0644\u0651\u0635 \u0648\u0631\u0642 \u0627\u0644\u0634\u0642\u0629", "\u0627\u0644\u0645\u0633\u062a\u0646\u062f\u0627\u062a", "2026-12-20", false, 1764000000L, null),
            GoalsStore.Goal("g3", "\u0623\u0642\u0631\u0623 \u062c\u0632\u0621 \u0645\u0646 \u0627\u0644\u0642\u0631\u0622\u0646 \u0643\u0644 \u064a\u0648\u0645", "\u0634\u062e\u0635\u064a", "", true, 1763000000L, 1764600000L),
        )
        return AppServices(store = MemoryStore(mapOf(GoalsStore.KEY to Json.write(rows.map { GoalsStore.toJson(it) }))), clock = { day })
    }
    @Test fun expenses320() = both("expenses") { ExpensesScreen(expenses(), NavState()) }
    @Test fun goals320() = both("goals") { GoalsScreen(goals(), NavState()) }

    @Test fun budget320() {
        val svc = expenses()
        val rows = listOf(
            ExpensesLog.Expense("e1", 180.0, "food", "\u063a\u062f\u0627 \u0628\u0631\u0647", "2026-12-01", 1764576000L),
            ExpensesLog.Expense("e6", 350.0, "custom_1", "\u0647\u062f\u064a\u0629 \u0639\u064a\u062f \u0645\u064a\u0644\u0627\u062f", "2026-12-03", 1764749000L),
        )
        both("budget") { eg.rafeeq.app.expenses.ui.BudgetPanel(svc, rows, onAdd = {}, onDelete = {}) }
    }
}
