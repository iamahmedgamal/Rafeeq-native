package eg.rafeeq.app
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.runtime.Composable
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.NavState
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test
class LaneAEShotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 2300))
    private fun both(name: String, c: @Composable () -> Unit) {
        paparazzi.snapshot("ae_$name") { RafeeqTheme { c() } }
        paparazzi.snapshot("ae_${name}_dark") { RafeeqTheme(theme = "classic", forceDark = true) { c() } }
    }
    @Test fun mushaf() = both("mushaf") { eg.rafeeq.app.worship.ui.MushafScreen(AppServices()) }
    @Test fun listen() = both("listen") { eg.rafeeq.app.worship.ui.ListenScreen(AppServices()) }
    @Test fun expenses() = both("expenses") { eg.rafeeq.app.expenses.ui.ExpensesScreen(AppServices(), NavState()) }
    @Test fun vault() = both("vault") { eg.rafeeq.app.vault.ui.VaultScreen(AppServices(), NavState()) }
    @Test fun vaultList() = both("vault_list") { eg.rafeeq.app.vault.ui.VaultScreen(AppServices(), NavState(), startUnlocked = true) }
    @Test fun vaultAdd() = both("vault_add") { eg.rafeeq.app.vault.ui.VaultScreen(AppServices(), NavState(), startUnlocked = true, startAdding = true) }
    @Test fun vaultCat() = both("vault_cat") { eg.rafeeq.app.vault.ui.VaultScreen(AppServices(), NavState(), startUnlocked = true, startAdding = true, startCategoryOpen = true) }
}
