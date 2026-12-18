package eg.rafeeq.app
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.ui.home.*
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test
class HomeShotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 2300))
    @Test fun home() { paparazzi.snapshot { RafeeqTheme { HomeScreen(homeCards(true), prayer = eg.rafeeq.app.worship.WorshipHelpers.getDatedPrayerState(eg.rafeeq.app.worship.PrayerDay("2026-12-04", "Africa/Cairo", mapOf("Fajr" to "05:09","Dhuhr" to "11:55","Asr" to "14:42","Maghrib" to "17:03","Isha" to "18:25")), null, java.time.Instant.parse("2026-12-04T12:00:00Z")), prayerPlace = "القاهرة", now = java.util.Date.from(java.time.Instant.parse("2026-12-04T12:00:00Z"))) } } }
    @Test fun homeDark() { paparazzi.snapshot { RafeeqTheme(theme = "classic", forceDark = true) { HomeScreen(homeCards(true), prayer = eg.rafeeq.app.worship.WorshipHelpers.getDatedPrayerState(eg.rafeeq.app.worship.PrayerDay("2026-12-04", "Africa/Cairo", mapOf("Fajr" to "05:09","Dhuhr" to "11:55","Asr" to "14:42","Maghrib" to "17:03","Isha" to "18:25")), null, java.time.Instant.parse("2026-12-04T12:00:00Z")), prayerPlace = "القاهرة", now = java.util.Date.from(java.time.Instant.parse("2026-12-04T12:00:00Z"))) } } }
}
