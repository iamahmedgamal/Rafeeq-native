package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.wrapContentHeight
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

/** Sample goals live in this test only. */
class GoalsShotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 1600))
    private fun both(name: String, c: @Composable () -> Unit) {
        paparazzi.snapshot("go_$name") { RafeeqTheme { Surface(Modifier.fillMaxSize()) { c() } } }
        paparazzi.snapshot("go_${name}_dark") { RafeeqTheme(theme = "classic", forceDark = true) { Surface(Modifier.fillMaxSize()) { c() } } }
    }
    private fun shifted(name: String, shift: Int, c: @Composable () -> Unit) {
        val body: @Composable () -> Unit = {
            androidx.compose.foundation.layout.Box(Modifier.fillMaxSize().clipToBounds()) {
                androidx.compose.foundation.layout.Box(
                    Modifier.wrapContentHeight(androidx.compose.ui.Alignment.Top, unbounded = true)
                        .offset(y = (-shift).dp)
                ) { c() }
            }
        }
        paparazzi.snapshot("go_$name") { RafeeqTheme { Surface(Modifier.fillMaxSize()) { body() } } }
        paparazzi.snapshot("go_${name}_dark") { RafeeqTheme(theme = "classic", forceDark = true) { Surface(Modifier.fillMaxSize()) { body() } } }
    }
    @Test fun empty() = both("empty") { GoalsScreen(AppServices(clock = { Instant.parse("2026-12-04T10:00:00Z") }), NavState()) }
    @Test fun list() {
        val rows = listOf(
            GoalsStore.Goal("g1", "أخلّص ورق الشقة", "المستندات", "2026-12-20", false, 1764000000L, null),
            GoalsStore.Goal("g2", "أوفر 5000 جنيه", "شخصي", "", false, 1764000000L, null),
            GoalsStore.Goal("g3", "أقرأ جزء من القرآن كل يوم", "شخصي", "", true, 1763000000L, 1764600000L),
        )
        val store = MemoryStore(mapOf(GoalsStore.KEY to Json.write(rows.map { GoalsStore.toJson(it) })))
        both("list") { GoalsScreen(AppServices(store = store, clock = { Instant.parse("2026-12-04T10:00:00Z") }), NavState()) }
    }
}
