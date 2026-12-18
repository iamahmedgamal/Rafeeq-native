package eg.rafeeq.app
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.ui.home.*
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test
class FabShotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 2300))
    @Test fun fabLight() { paparazzi.snapshot { RafeeqTheme { HomeScreen(homeCards(true), askFabForceVisible = true) } } }
    @Test fun fabDark() { paparazzi.snapshot { RafeeqTheme(theme = "classic", forceDark = true) { HomeScreen(homeCards(true), askFabForceVisible = true) } } }
    @Test fun fabHiddenAtTop() { paparazzi.snapshot { RafeeqTheme { HomeScreen(homeCards(true)) } } }
}
