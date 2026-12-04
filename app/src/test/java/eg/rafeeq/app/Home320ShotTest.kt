package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.ui.home.*
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/** 320dp-wide Play home, the narrow layout the legacy breakpoints care about. */
class Home320ShotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 640, screenHeight = 1400, density = com.android.resources.Density.XHIGH))
    private fun shot(name: String, dark: Boolean) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            HomeScreen(homeCards(false), prayer = eg.rafeeq.app.worship.WorshipHelpers.getDatedPrayerState(eg.rafeeq.app.worship.PrayerDay("2026-12-04", "Africa/Cairo", mapOf("Fajr" to "05:09", "Dhuhr" to "11:55", "Asr" to "14:42", "Maghrib" to "17:03", "Isha" to "18:25")), null, java.time.Instant.parse("2026-12-04T12:00:00Z")),
                prayerPlace = "القاهرة", healthFeatures = false, proBadge = "عضو مميز", unreadSupport = 2, expensesThisMonth = "1,240.50 ج.م", expensesIsPlaceholder = false,
                now = java.util.Date.from(java.time.Instant.parse("2026-12-04T12:00:00Z")))
        }
    }
    @Test fun light() = shot("play_320", false)
    @Test fun dark() = shot("play_320_dark", true)
}
