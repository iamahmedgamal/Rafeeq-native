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
import eg.rafeeq.app.worship.ui.ListenScreen
import org.junit.Rule
import org.junit.Test

/** The listening card at 320dp, both themes: the heading, the helper line, the surah picker and the three buttons. */
class WorshipListenShotTest {
    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 640, screenHeight = 1300, density = Density.XHIGH)
    )

    private fun both(name: String, c: @Composable () -> Unit) {
        paparazzi.snapshot("${name}_light") { RafeeqTheme { Surface(Modifier.fillMaxSize()) { c() } } }
        paparazzi.snapshot("${name}_dark") { RafeeqTheme(theme = "classic", forceDark = true) { Surface(Modifier.fillMaxSize()) { c() } } }
    }

    @Test fun listen320() = both("listen_320") { ListenScreen(AppServices(store = MemoryStore())) }

    /** The worship screen as it opens, at 320dp: the prayer card, the wird and the rest of the stack. */
    @Test fun worship320() = both("worship_320") {
        eg.rafeeq.app.worship.ui.WorshipScreen(AppServices(store = MemoryStore()), eg.rafeeq.app.nav.NavState())
    }
}
