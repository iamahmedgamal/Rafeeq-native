package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.ui.home.*
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/** The shipped Play build of Home: HEALTH_FEATURES off, Pro badge, two unread support messages. Sample data lives in this test only. */
class HomePlayShotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 2300))
    private fun play(startScrollPx: Int = 0) = @Composable {
        HomeScreen(homeCards(false), prayer = eg.rafeeq.app.worship.WorshipHelpers.getDatedPrayerState(eg.rafeeq.app.worship.PrayerDay("2026-12-04", "Africa/Cairo", mapOf("Fajr" to "05:09", "Dhuhr" to "11:55", "Asr" to "14:42", "Maghrib" to "17:03", "Isha" to "18:25")), null, java.time.Instant.parse("2026-12-04T12:00:00Z")),
            prayerPlace = "القاهرة", healthFeatures = false, proBadge = "عضو مميز", unreadSupport = 2, expensesThisMonth = "1,240.50 ج.م", expensesIsPlaceholder = false, startScrollPx = startScrollPx,
            now = java.util.Date.from(java.time.Instant.parse("2026-12-04T12:00:00Z")))
    }
    @Test fun playBottom() { paparazzi.snapshot("play_home_bottom") { RafeeqTheme { play(2300)() } } }
    @Test fun playLight() { paparazzi.snapshot("play_home") { RafeeqTheme { play()() } } }
    @Test fun playDark() { paparazzi.snapshot("play_home_dark") { RafeeqTheme(theme = "classic", forceDark = true) { play()() } } }
}
