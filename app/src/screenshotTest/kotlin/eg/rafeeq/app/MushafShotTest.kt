package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.android.resources.Density
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.ui.theme.RafeeqTheme
import eg.rafeeq.app.worship.ui.MushafScreen
import eg.rafeeq.app.worship.ui.NoMushafCache
import org.junit.Rule
import org.junit.Test

/** The mushaf tab at 320dp, both themes: the banner, the resume row of three actions, the source line and the rest. */
class MushafShotTest {
    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 640, screenHeight = 3400, density = Density.XHIGH)
    )

    private fun both(name: String, c: @Composable () -> Unit) {
        paparazzi.snapshot("${name}_light") { RafeeqTheme { Surface(Modifier.fillMaxSize()) { c() } } }
        paparazzi.snapshot("${name}_dark") { RafeeqTheme(theme = "classic", forceDark = true) { Surface(Modifier.fillMaxSize()) { c() } } }
    }

    /** Hosted exactly as the app hosts it (ScreenScaffold's scrolling column) - a bare Surface stacks the cards. */
    @Test fun mushaf320() = both("mushaf_320") {
        eg.rafeeq.app.ui.kit.ScreenScaffold("العبادات", eg.rafeeq.app.nav.NavState()) {
            // The empty-cache state, deliberately: the screen takes its cache from the caller now, and
            // this shot is the nothing-cached banner, so the empty double is passed explicitly.
            MushafScreen(AppServices(store = MemoryStore()), cache = NoMushafCache)
        }
    }
}

