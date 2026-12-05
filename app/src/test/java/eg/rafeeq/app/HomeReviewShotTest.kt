package eg.rafeeq.app

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import eg.rafeeq.app.ui.home.HomeScreen
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.util.Date

/**
 * The prayer card's own title, which legacy writes as «الصلاة الجاية» when it knows the next prayer and «مواقيت
 * الصلاة» when it does not (HomeHub.jsx:204). Both states are framed here so the fallback can be read rather than
 * assumed.
 */
class HomeReviewShotTest {

    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 960, screenHeight = 1000, density = Density.XHIGH)
    )

    private val now = Date.from(Instant.parse("2026-12-04T12:00:00Z"))

    private fun cards() = eg.rafeeq.app.ui.home.homeCards(true)

    private fun shot(name: String, c: @Composable () -> Unit) {
        paparazzi.snapshot(name) { RafeeqTheme { Surface(Modifier.fillMaxSize()) { c() } } }
    }

    @Test fun bellWithUnread() = shot("home_bell_unread") {
        HomeScreen(cards(), prayer = null, prayerPlace = null, now = now, unreadInbox = 3)
    }

    @Test fun bellWithoutUnread() = shot("home_bell_clear") {
        HomeScreen(cards(), prayer = null, prayerPlace = null, now = now, unreadInbox = 0)
    }

    @Test fun homeWithoutTimes() = shot("home_no_times") {
        HomeScreen(cards(), prayer = null, prayerPlace = null, now = now)
    }
}
