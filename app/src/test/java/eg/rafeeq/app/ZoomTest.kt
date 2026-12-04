package eg.rafeeq.app
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.font.FontWeight
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.ui.home.*
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test
class ZoomTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 700))
    // The real card title string from homeCards(), drawn the way the home card draws it (14sp bold) but at 5x density.
    @Test fun transitTitle5x() {
        val t = homeCards(true).first { it.id == "transit" }.title
        paparazzi.snapshot { RafeeqTheme { CompositionLocalProvider(LocalDensity provides Density(5f, 1f)) {
            Box(Modifier.fillMaxSize()) { Text(t, fontSize = 14.sp, fontWeight = FontWeight.Bold) } } } }
    }
}
