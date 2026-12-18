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
class EditShotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 2800))
    @Test fun edit() { paparazzi.snapshot { RafeeqTheme { Column(Modifier.padding(16.dp)) { EditGrid(HomeModel.groups(true).first().cards, {}) } } } }
    @Test fun editDark() { paparazzi.snapshot { RafeeqTheme(theme = "classic", forceDark = true) { Column(Modifier.padding(16.dp)) { EditGrid(HomeModel.groups(true).first().cards, {}) } } } }
}
