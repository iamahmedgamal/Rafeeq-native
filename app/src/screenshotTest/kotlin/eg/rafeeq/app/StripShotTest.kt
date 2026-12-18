package eg.rafeeq.app
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.ui.home.*
import eg.rafeeq.app.ui.theme.RafeeqTheme
import androidx.compose.runtime.CompositionLocalProvider
import org.junit.Rule
import org.junit.Test
class StripShotTest {
    // 411dp wide (wide variant, shows condition label)
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 2300))
    private val w = WeatherNow("القاهرة", 24, "غائم جزئياً") // test fixture only
    @Test fun stripsWide() { paparazzi.snapshot { RafeeqTheme { CompositionLocalProvider(androidx.compose.ui.platform.LocalConfiguration provides android.content.res.Configuration().apply { screenWidthDp = 440 }) { Column(Modifier.padding(16.dp)) { WeatherFxStrip(w, 50.12, true) } } } } }
    @Test fun strips() { paparazzi.snapshot { RafeeqTheme { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        WeatherFxStrip(w, 50.12, true); WeatherFxStrip(null, 50.12, true); WeatherFxStrip(w, null, true); WeatherFxStrip(w, 50.12, false)
    } } } }
    @Test fun stripsDark() { paparazzi.snapshot { RafeeqTheme(theme = "classic", forceDark = true) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        WeatherFxStrip(w, 50.12, true); WeatherFxStrip(null, 50.12, true)
    } } } }
}
