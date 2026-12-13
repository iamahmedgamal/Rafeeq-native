package eg.rafeeq.app

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import eg.rafeeq.app.pro.ui.SubscriptionCard
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/**
 * The Pro card expanded, whole, at 1x so the bottom of it fits in a 1000px frame. The point is the last line: main
 * saw «أشكال إضافية لبطاقات رفيق» clipped through the letters at the bottom edge.
 */
class ProSheetClipShotTest {
    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 393, screenHeight = 1000, density = Density.MEDIUM)
    )

    private fun shot(name: String, dark: Boolean = false) = paparazzi.snapshot(name) {
        val content: @Composable () -> Unit = {
            Surface(Modifier.fillMaxSize()) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    SubscriptionCard(status = null, loading = false, viaFamily = false, startExpanded = true, onOpenPlayStore = {})
                }
            }
        }
        if (dark) RafeeqTheme(theme = "classic", forceDark = true) { content() } else RafeeqTheme { content() }
    }

    /** The card inside the profile sheet's real panel: the sheet's own 640dp cap is what can clip a last line. */
    @Test fun proInPanel() = paparazzi.snapshot("pro_in_panel") {
        RafeeqTheme {
            Surface(Modifier.fillMaxSize()) {
                androidx.compose.foundation.layout.Box(Modifier.fillMaxSize(), contentAlignment = androidx.compose.ui.Alignment.BottomCenter) {
                    eg.rafeeq.app.profile.PfSheetPanel("رفيق Pro", {}, Modifier.heightIn(max = 640.dp)) {
                        SubscriptionCard(status = null, loading = false, viaFamily = false, startExpanded = true, onOpenPlayStore = {})
                    }
                }
            }
        }
    }

    @Test fun proCardWhole() = shot("pro_card_whole")
    @Test fun proCardWholeDark() = shot("pro_card_whole_dark", dark = true)
}
