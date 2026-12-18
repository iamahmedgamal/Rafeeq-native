package eg.rafeeq.app
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.NavState
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test
/** Pattern for lane screens: render inside RafeeqTheme with PIXEL_5 at 2300dp; PNGs land in app/build/reports/paparazzi/debug/images. */
class LaneShotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 2300))
    @Test fun transit() { paparazzi.snapshot("transit") { RafeeqTheme { eg.rafeeq.app.transit.ui.TransitScreen(NavState(), AppServices()) } } }
    @Test fun communityFeed() { paparazzi.snapshot("community") { RafeeqTheme { eg.rafeeq.app.community.ui.CommunityFeedScreen(NavState(), AppServices(), eg.rafeeq.app.community.NoBackendCommunityRepository) } } }
    @Test fun communityFake() { paparazzi.snapshot("community_fake") { RafeeqTheme { eg.rafeeq.app.community.ui.CommunityFeedScreen(NavState(), AppServices(), eg.rafeeq.app.community.FakeCommunityRepository()) } } }
    @Test fun communityFakeDark() { paparazzi.snapshot("community_fake_dark") { RafeeqTheme(theme = "classic", forceDark = true) { eg.rafeeq.app.community.ui.CommunityFeedScreen(NavState(), AppServices(), eg.rafeeq.app.community.FakeCommunityRepository()) } } }
    @Test fun transitTrains() { paparazzi.snapshot("transit_trains") { RafeeqTheme { eg.rafeeq.app.transit.ui.TransitScreen(NavState(), AppServices(), "trains") } } }
    @Test fun transitTrainsDark() { paparazzi.snapshot("transit_trains_dark") { RafeeqTheme(theme = "classic", forceDark = true) { eg.rafeeq.app.transit.ui.TransitScreen(NavState(), AppServices(), "trains") } } }
}
