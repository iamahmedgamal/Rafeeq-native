package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.expenses.Json
import eg.rafeeq.app.goals.GoalsStore
import eg.rafeeq.app.goals.ui.GoalsScreen
import eg.rafeeq.app.nav.NavState
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test
import java.time.Instant

/** Whole-page goals shot on a tall device so the goal rows (done and undone) are in frame. Sample data only. */
class GoalsTallShotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 3000))
    private fun screen(): @Composable () -> Unit = {
        val rows = listOf(
            GoalsStore.Goal("g1", "\u0623\u062e\u0644\u0651\u0635 \u0648\u0631\u0642 \u0627\u0644\u0634\u0642\u0629", "\u0627\u0644\u0645\u0633\u062a\u0646\u062f\u0627\u062a", "2026-12-20", false, 1764000000L, null),
            GoalsStore.Goal("g2", "\u0623\u0648\u0641\u0631 5000 \u062c\u0646\u064a\u0647", "\u0634\u062e\u0635\u064a", "", false, 1764000000L, null),
            GoalsStore.Goal("g3", "\u0623\u0642\u0631\u0623 \u062c\u0632\u0621 \u0645\u0646 \u0627\u0644\u0642\u0631\u0622\u0646 \u0643\u0644 \u064a\u0648\u0645", "\u0634\u062e\u0635\u064a", "", true, 1763000000L, 1764600000L),
        )
        val store = MemoryStore(mapOf(GoalsStore.KEY to Json.write(rows.map { GoalsStore.toJson(it) })))
        GoalsScreen(AppServices(store = store, clock = { Instant.parse("2026-12-04T10:00:00Z") }), NavState())
    }
    @Test fun listTall() {
        paparazzi.snapshot("go_tall") { RafeeqTheme { Surface(Modifier.fillMaxSize()) { screen()() } } }
        paparazzi.snapshot("go_tall_dark") { RafeeqTheme(theme = "classic", forceDark = true) { Surface(Modifier.fillMaxSize()) { screen()() } } }
    }
}
