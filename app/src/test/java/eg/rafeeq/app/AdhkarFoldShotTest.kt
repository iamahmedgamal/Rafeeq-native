package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.android.resources.Density
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/** The adhkar tab at a real phone viewport (320x640dp), to see how much of the first dhikr is above the fold. */
class AdhkarFoldShotTest {
    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 640, screenHeight = 1280, density = Density.XHIGH)
    )

    @Test fun tasbihFold() {
        paparazzi.snapshot("tasbih_320_dark") {
            RafeeqTheme(theme = "classic", forceDark = true) {
                // The app hosts the tab inside a scrolling column; without that wrapper the card inherits the
                // surface's minimum height and reads as a card running to the bottom of the screen.
                Surface(Modifier.fillMaxSize()) {
                    Column(Modifier.fillMaxWidth()) {
                        eg.rafeeq.app.worship.ui.TasbihScreen(AppServices(store = MemoryStore()))
                    }
                }
            }
        }
    }

    @Test fun adhkarFold() {
        paparazzi.snapshot("adhkar_fold_320_dark") {
            RafeeqTheme(theme = "classic", forceDark = true) {
                Surface(Modifier.fillMaxSize()) { eg.rafeeq.app.worship.ui.AdhkarScreen(AppServices(store = MemoryStore())) }
            }
        }
    }
}
