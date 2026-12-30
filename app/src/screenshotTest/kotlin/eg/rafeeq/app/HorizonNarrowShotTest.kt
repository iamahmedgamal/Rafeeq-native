package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import eg.rafeeq.app.ui.home.HomeScreen
import eg.rafeeq.app.ui.home.NextTrip
import eg.rafeeq.app.ui.home.TodayRows
import eg.rafeeq.app.ui.home.homeCards
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.util.Date

/** «الأفق» home at 320dp with the text at 1.5x: the hero, the arc labels and the tiles must not clip. */
class HorizonNarrowShotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 640, screenHeight = 2200, density = Density.XHIGH, fontScale = 1.5f))

    @Test fun narrowLargeText() = paparazzi.snapshot("hz_home_320_150") {
        RafeeqTheme(theme = "classic", forceDark = true) {
            val prayer = eg.rafeeq.app.worship.WorshipHelpers.getDatedPrayerState(
                eg.rafeeq.app.worship.PrayerDay("2026-12-04", "Africa/Cairo", mapOf("Fajr" to "05:09", "Dhuhr" to "11:55", "Asr" to "14:42", "Maghrib" to "17:03", "Isha" to "18:25")),
                null, Instant.parse("2026-12-04T12:00:00Z"))
            HomeScreen(homeCards(true), prayer = prayer, prayerPlace = "القاهرة", healthFeatures = true, expensesToday = "4,350 ج.م",
                now = Date.from(Instant.parse("2026-12-04T12:00:00Z")),
                todayRows = TodayRows(trip = NextTrip("تجديد جواز السفر"), expiring = "رخصة القيادة" to 12L))
        }
    }
}
