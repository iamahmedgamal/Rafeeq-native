package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import eg.rafeeq.app.ui.kit.OfflineNotice
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/**
 * The whole open notice in one frame. Paparazzi downsizes a tall frame to fit 1000px, so this is smaller than the
 * 393dp shots; it exists to show that both groups are on the card, not to judge the type.
 */
class OfflineFullShotTest {

    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 1080, screenHeight = 2000))

    @Test fun wholeCard() = paparazzi.snapshot("off_full") {
        RafeeqTheme(theme = "classic") {
            Surface(Modifier.fillMaxSize()) { OfflineNotice(offline = true, healthFeatures = true, startExpanded = true) }
        }
    }
}
