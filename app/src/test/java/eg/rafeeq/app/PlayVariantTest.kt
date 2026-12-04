package eg.rafeeq.app
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.ui.home.*
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
class PlayVariantTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 2300))
    @Test fun noFamilyCardOrTabInPlayBuild() {
        assertTrue(HomeModel.groups(false).first().cards.none { it.id == "family" })
        assertTrue(legacyTabs(false).none { it.id == "family" })
        assertTrue(HomeModel.groups(true).first().cards.any { it.id == "family" })
    }
    @Test fun playHome() { paparazzi.snapshot { RafeeqTheme { HomeScreen(HomeModel.groups(false).first().cards, healthFeatures = false, todayRows = TodayRows(NextVaccine("x", 1), NextMed("y", "z"), NextTrip("رحلة")), askFabForceVisible = false) } } }
}
