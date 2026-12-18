package eg.rafeeq.app
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.ui.home.*
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test
class EditHomeShotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 2300))
    private val g get() = HomeModel.groups(true).first()
    @Test fun editHeader() { paparazzi.snapshot { RafeeqTheme { HomeScreen(g.cards, startInEdit = true, userOrder = null, askFabForceVisible = false) } } }
    @Test fun normalWithUserOrder() { paparazzi.snapshot { RafeeqTheme { HomeScreen(HomeModel.groups(true, userOrder = listOf("abroad")).first().cards, groupTitle = "ترتيبي", userOrder = listOf("abroad"), askFabForceVisible = false) } } }
}
