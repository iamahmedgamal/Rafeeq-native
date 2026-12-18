package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.unit.dp
import com.android.resources.Density
import eg.rafeeq.app.ui.kit.OfflineNotice
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/** The offline banner at 393dp: collapsed and open, light and dark. */
class OfflineReviewShotTest {

    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 786, screenHeight = 1000, density = Density.XHIGH)
    )

    private fun shot(name: String, dark: Boolean, expanded: Boolean, health: Boolean = true) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            Surface(Modifier.fillMaxSize()) {
                OfflineNotice(offline = true, healthFeatures = health, startExpanded = expanded)
            }
        }
    }

    @Test fun collapsed() = shot("off_collapsed", false, false)
    @Test fun open() = shot("off_open", false, true)
    @Test fun openDark() = shot("off_open_dark", true, true)
    /** The open card is taller than the 500dp frame, so the lower half is photographed on its own, as a phone would
     *  show it after a scroll. Same composable, shifted up. */
    @Test fun openBottom() = paparazzi.snapshot("off_open_bottom") {
        RafeeqTheme(theme = "classic") {
            Surface(Modifier.fillMaxSize()) {
                androidx.compose.foundation.layout.Box(Modifier.fillMaxSize()) {
                    androidx.compose.foundation.layout.Box(Modifier.offset(y = (-300).dp)) {
                        OfflineNotice(offline = true, healthFeatures = true, startExpanded = true)
                    }
                }
            }
        }
    }

    @Test fun playBuildChip() = shot("off_play_build", false, true, health = false)
}
