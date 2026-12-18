package eg.rafeeq.app
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.pro.*
import eg.rafeeq.app.pro.ui.*
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test
class ProShotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 2300))
    private fun both(name: String, c: @Composable () -> Unit) {
        paparazzi.snapshot("pro_$name") { RafeeqTheme { androidx.compose.material3.Surface(color = androidx.compose.material3.MaterialTheme.colorScheme.background) { c() } } }
        paparazzi.snapshot("pro_${name}_dark") { RafeeqTheme(theme = "classic", forceDark = true) { androidx.compose.material3.Surface(color = androidx.compose.material3.MaterialTheme.colorScheme.background) { c() } } }
    }
    @Test fun cards() = both("cards") {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            ProBanner(false, false, true) {}
            ProLimitCard(ProCopy.limitMessage("document", ProPolicy(), true), true, {})
            ProGate(false, false, description = "تصدير مصروفاتك كملف CSV", content = {})
            ProUpsellCard(ProPolicy(), true, {}, {})
        }
    }
}
