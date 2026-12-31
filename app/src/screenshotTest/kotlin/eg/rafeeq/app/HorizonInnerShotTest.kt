package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.NavState
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test
import java.time.Instant

/** «الأفق» on the inner screens that share ScreenScaffold: goals, schools, offices, inbox, emergency, community. */
class HorizonInnerShotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    private fun s() = AppServices(clock = { Instant.parse("2026-12-04T10:00:00Z") })
    private fun dark(name: String, body: @androidx.compose.runtime.Composable () -> Unit) =
        paparazzi.snapshot(name) { RafeeqTheme(theme = "classic", forceDark = true) { body() } }
    private fun light(name: String, body: @androidx.compose.runtime.Composable () -> Unit) =
        paparazzi.snapshot(name) { RafeeqTheme(theme = "classic") { body() } }

    @Test fun goals() = dark("hzi_goals") { eg.rafeeq.app.goals.ui.GoalsScreen(s(), NavState()) }
    @Test fun goalsLight() = light("hzi_goals_light") { eg.rafeeq.app.goals.ui.GoalsScreen(s(), NavState()) }
    @Test fun schools() = dark("hzi_schools") { eg.rafeeq.app.schools.ui.SchoolsScreen(s(), NavState()) }
    @Test fun offices() = dark("hzi_offices") { eg.rafeeq.app.offices.ui.OfficesScreen(s(), NavState()) }
    @Test fun inbox() = dark("hzi_inbox") { eg.rafeeq.app.inbox.InboxScreen(s(), NavState()) }
    @Test fun emergency() = dark("hzi_emergency") { eg.rafeeq.app.lanes.EmergencyLane.Content(s(), NavState(), null) }
    @Test fun community() = dark("hzi_community") { eg.rafeeq.app.community.ui.CommunityFeedScreen(NavState(), s(), eg.rafeeq.app.community.FakeCommunityRepository()) }
}
