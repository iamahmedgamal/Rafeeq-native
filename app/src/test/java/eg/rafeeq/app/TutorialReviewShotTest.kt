package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.android.resources.Density
import eg.rafeeq.app.tutorial.TutorialData
import eg.rafeeq.app.tutorial.TutorialPanel
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/** The section guides at 393dp, light and dark, for the tabs whose copy changed. */
class TutorialReviewShotTest {

    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 786, screenHeight = 1000, density = Density.XHIGH)
    )

    private fun shot(name: String, tab: String, dark: Boolean) = paparazzi.snapshot(name) {
        val t = TutorialData.ALL.getValue(tab)
        RafeeqTheme(theme = "classic", forceDark = dark) {
            Surface(Modifier.fillMaxSize()) { TutorialPanel(t, {}) }
        }
    }

    @Test fun worship() = shot("tutr_worship", "worship", false)
    @Test fun worshipDark() = shot("tutr_worship_dark", "worship", true)
    @Test fun family() = shot("tutr_family", "family", false)
    @Test fun vault() = shot("tutr_vault", "vault", false)
    @Test fun services() = shot("tutr_services", "services", false)
}
