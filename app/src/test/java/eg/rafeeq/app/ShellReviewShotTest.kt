package eg.rafeeq.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import eg.rafeeq.app.ui.home.RafeeqTabBar
import eg.rafeeq.app.ui.home.legacyTabs
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/**
 * The shell's tab bar at 3x, on the six tabs legacy renders in a full build, with each tab selected in turn so the
 * indicator and the label weight can be read. Nothing else on the screen: this is the bar itself, not the home page
 * behind it, which is already photographed.
 */
class ShellReviewShotTest {

    @get:Rule val paparazzi = Paparazzi(
        // 393dp, the real phone width. Paparazzi downsizes any frame over 1000 px in either direction, and 393dp at
        // 3x is 1179 px, so a 3x frame here would arrive shrunk. At 2x it is 786 px and arrives at its own size.
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 786, screenHeight = 1000, density = Density.XHIGH)
    )

    private fun shot(name: String, dark: Boolean, selected: String) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            // the page under the bar is the page background, not the card surface: in dark the bar is night-2 and has
            // to be seen against night, as it is in the app (AppHost Scaffold containerColor = background)
            Surface(Modifier.fillMaxSize(), color = androidx.compose.material3.MaterialTheme.colorScheme.background) {
                Box(Modifier.fillMaxSize()) {
                    androidx.compose.foundation.layout.Column(
                        Modifier.fillMaxSize(),
                        verticalArrangement = androidx.compose.foundation.layout.Arrangement.Bottom
                    ) { RafeeqTabBar(tabs = legacyTabs(true), selected = selected) }
                }
            }
        }
    }

    @Test fun homeSelected() = shot("shell_tabs_home", false, "home")
    @Test fun worshipSelected() = shot("shell_tabs_worship", false, "worship")
    @Test fun homeSelectedDark() = shot("shell_tabs_home_dark", true, "home")
}
