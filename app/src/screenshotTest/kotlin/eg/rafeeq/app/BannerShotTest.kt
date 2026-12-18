package eg.rafeeq.app
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.ui.home.*
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test
class BannerShotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 2300))
    @Test fun banner() { paparazzi.snapshot { RafeeqTheme { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LiveBannerCard("نص تجريبي للإعلان", "vault") {}; LiveBannerCard("نص بلا وجهة", null) {} } } } }
    @Test fun bannerDark() { paparazzi.snapshot { RafeeqTheme(theme = "classic", forceDark = true) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        LiveBannerCard("نص تجريبي للإعلان", "vault") {}; LiveBannerCard("نص بلا وجهة", null) {} } } } }
}
