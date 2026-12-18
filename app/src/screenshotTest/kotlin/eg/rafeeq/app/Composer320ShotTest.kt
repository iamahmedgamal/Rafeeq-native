package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.android.resources.Density
import eg.rafeeq.app.community.FakeCommunityRepository
import eg.rafeeq.app.community.ui.PostComposer
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/** The composer at 320dp, light and dark: the room and tag chip strips wrap instead of scrolling off the frame. */
class Composer320ShotTest {
    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 640, screenHeight = 1500, density = Density.XHIGH)
    )

    private fun shot(dark: Boolean) {
        paparazzi.snapshot(if (dark) "composer320_dark" else "composer320") {
            RafeeqTheme(theme = "classic", forceDark = dark) {
                Surface(Modifier.fillMaxSize()) {
                    PostComposer(FakeCommunityRepository(), health = true, isPro = false, isAdmin = false, onDone = {}, onMessage = {})
                }
            }
        }
    }

    @Test fun composer320() { shot(false); shot(true) }
}
