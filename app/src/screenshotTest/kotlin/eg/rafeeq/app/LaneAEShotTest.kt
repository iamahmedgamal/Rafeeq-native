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
/** A file store that holds nothing: the shots show the mushaf before any page is downloaded. */
private object ShotMushafStore : eg.rafeeq.app.mushaf.MushafFileStore {
    override fun pageFile(page: Int, format: eg.rafeeq.app.mushaf.MushafPageFormat): java.io.File =
        java.io.File("/nonexistent/mushaf/$page.${format.extension}")
    override fun ayahinfoFile(width: Int): java.io.File = java.io.File("/nonexistent/mushaf/ayahinfo-$width.db")
    override fun listPageFiles(): List<java.io.File> = emptyList()
    override fun clearAll(): Boolean = true
}
private fun shotMushafCache() = eg.rafeeq.app.mushaf.MushafCache(ShotMushafStore)

    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 2300))
    private fun both(name: String, c: @Composable () -> Unit) {
        paparazzi.snapshot("ae_$name") { RafeeqTheme { c() } }
        paparazzi.snapshot("ae_${name}_dark") { RafeeqTheme(theme = "classic", forceDark = true) { c() } }
    }
    @Test fun mushaf() = both("mushaf") { eg.rafeeq.app.worship.ui.MushafScreen(AppServices(), cache = shotMushafCache()) }
    @Test fun listen() = both("listen") { eg.rafeeq.app.worship.ui.ListenScreen(AppServices()) }
    @Test fun expenses() = both("expenses") { eg.rafeeq.app.expenses.ui.ExpensesScreen(AppServices(), NavState()) }
    @Test fun vault() = both("vault") { eg.rafeeq.app.vault.ui.VaultScreen(AppServices(), NavState()) }
    @Test fun vaultList() = both("vault_list") { eg.rafeeq.app.vault.ui.VaultScreen(AppServices(), NavState(), startUnlocked = true) }
    @Test fun vaultAdd() = both("vault_add") { eg.rafeeq.app.vault.ui.VaultScreen(AppServices(), NavState(), startUnlocked = true, startAdding = true) }
    /** A generated placeholder page stands in for a scanned document. */
    private val page = "data:image/png;base64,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"
    private val sampleDoc = mapOf<String, Any?>("id" to "d1", "title" to "بطاقة تأمين تجريبية", "cat" to "وثائق", "expiry" to "2027-01-31", "images" to listOf(page))
    @Test fun vaultViewer() = both("vault_viewer") { eg.rafeeq.app.vault.ui.VaultScreen(AppServices(), NavState(), docs = eg.rafeeq.app.vault.MemoryVaultDocuments(listOf(sampleDoc)), startUnlocked = true, startViewDoc = sampleDoc) }
    @Test fun vaultEmpty() = both("vault_empty") { eg.rafeeq.app.vault.ui.VaultScreen(AppServices(), NavState(), startUnlocked = true) }
    @Test fun vaultCat() = both("vault_cat") { eg.rafeeq.app.vault.ui.VaultScreen(AppServices(), NavState(), startUnlocked = true, startAdding = true, startCategoryOpen = true) }
}
