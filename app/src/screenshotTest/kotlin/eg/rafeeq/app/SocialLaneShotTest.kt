package eg.rafeeq.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.NavState
import eg.rafeeq.app.profile.ThemesSheetBody
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.ui.kit.ScreenScaffold
import eg.rafeeq.app.ui.theme.RafeeqTheme
import eg.rafeeq.app.vault.ui.VaultScreen
import eg.rafeeq.app.worship.ui.MushafScreen
import org.junit.Rule
import org.junit.Test

/**
 * Frames for the social lane, at the capture size the earlier set used (393dp at 2x).
 *
 * Nothing here carries a date or a clock time, and nothing carries a real document or a real name: the mushaf tab
 * shows the surah list with nothing downloaded, the vault is empty, and the theme picker is the real sheet with the
 * real theme names.
 */
class SocialLaneShotTest {
/** A file store that holds nothing: the shots show the mushaf before any page is downloaded. */
private object ShotMushafStore : eg.rafeeq.app.mushaf.MushafFileStore {
    override fun pageFile(page: Int, format: eg.rafeeq.app.mushaf.MushafPageFormat): java.io.File =
        java.io.File("/nonexistent/mushaf/$page.${format.extension}")
    override fun ayahinfoFile(width: Int): java.io.File = java.io.File("/nonexistent/mushaf/ayahinfo-$width.db")
    override fun listPageFiles(): List<java.io.File> = emptyList()
    override fun clearAll(): Boolean = true
}
private fun shotMushafCache() = eg.rafeeq.app.mushaf.MushafCache(ShotMushafStore)

    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 786, screenHeight = 1000, density = Density.XHIGH)
    )

    private fun both(name: String, content: @Composable () -> Unit) {
        paparazzi.snapshot("${name}_light") { RafeeqTheme { Surface(Modifier.fillMaxSize()) { content() } } }
        paparazzi.snapshot("${name}_dark") { RafeeqTheme(theme = "classic", forceDark = true) { Surface(Modifier.fillMaxSize()) { content() } } }
    }

    /** The mushaf tab: the surah list, nothing downloaded, so no page content and no date. */
    @Test fun mushafTab() = both("social_mushaf") {
        ScreenScaffold("العبادات", NavState()) { MushafScreen(AppServices(store = MemoryStore()), cache = shotMushafCache()) }
    }

    /** The documents vault, locked-open and empty: the empty state, not a document. */
    @Test fun vaultEmpty() = both("social_vault") {
        VaultScreen(AppServices(store = MemoryStore()), NavState(), startUnlocked = true)
    }

    /** The theme picker, the real sheet with the real theme names. */
    @Test fun themes() = both("social_themes") {
        androidx.compose.foundation.layout.Column(Modifier.fillMaxSize()) {
            ThemesSheetBody("classic", false, emptySet(), "", {}, {})
        }
    }
}
