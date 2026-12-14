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
    /**
     * «بيتك» is removed from BOTH builds (Ahmed, 13 Dec 2026): no home card,
     * no tab, in Play or website. The emergency tile and the emergency card
     * are gone from the app entirely, so no build shows them.
     */
    @Test fun familyIsInNeitherBuildAndEmergencyIsInNeither() {
        assertTrue(HomeModel.groups(false).first().cards.none { it.id == "family" })
        assertFalse(legacyTabs().any { it.id == "family" })
        assertTrue(HomeModel.groups(true).first().cards.none { it.id == "family" })
        assertTrue(HomeModel.groups(false).first().cards.none { it.id == "emergency" })
        assertTrue(HomeModel.groups(true).first().cards.none { it.id == "emergency" })
    }
    @Test fun playHome() { paparazzi.snapshot { RafeeqTheme { HomeScreen(HomeModel.groups(false).first().cards, healthFeatures = false, todayRows = TodayRows(NextTrip("رحلة")), askFabForceVisible = false) } } }
}
