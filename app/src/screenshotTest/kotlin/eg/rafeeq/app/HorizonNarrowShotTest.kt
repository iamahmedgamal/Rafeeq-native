package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import eg.rafeeq.app.ui.home.HomeScreen
import eg.rafeeq.app.ui.home.NextTrip
import eg.rafeeq.app.ui.home.TodayRows
import eg.rafeeq.app.ui.home.homeCards
import eg.rafeeq.app.ui.theme.RafeeqTheme
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.unit.dp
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

    @Test fun profileLarge() = paparazzi.snapshot("hz_profile_320_150") {
        RafeeqTheme(theme = "classic", forceDark = true) {
            androidx.compose.material3.Surface(androidx.compose.ui.Modifier.fillMaxSize()) {
                eg.rafeeq.app.profile.ProfileScreen(eg.rafeeq.app.profile.ProfileUser("sample.user@example.com", "uid-sample", "Sample User", "اسم تجريبي", "sample_user", "av_1", "default", 90, 3, "", emptyList()),
                    "dark", {}, "medium", {}, "كلاسيك", 5, false, "2.10.53", "1", unreadSupport = 2, onOpenSupport = {}, scrollable = false)
            }
        }
    }

    @Test fun prayersLarge() = paparazzi.snapshot("hz_prayers_320_150") {
        val now = java.time.ZonedDateTime.now(eg.rafeeq.app.worship.PrayerCalendar.EGYPT)
        fun hm(m: Long) = now.plusMinutes(m).let { "%02d:%02d".format(it.hour, it.minute) }
        val key = "%04d-%02d-%02d".format(now.year, now.monthValue, now.dayOfMonth)
        val snap = "{\"dateKey\":\"2026-12-30\",\"timezone\":\"Africa/Cairo\",\"timings\":{\"Fajr\":\"05:16\",\"Sunrise\":\"06:48\"," +
            "\"Dhuhr\":\"11:56\",\"Asr\":\"14:45\",\"Maghrib\":\"17:05\",\"Isha\":\"18:27\"}," +
            "\"hijri\":\"21-07-1448\",\"dateReadable\":\"30 ديسمبر 2026\",\"gov\":\"القاهرة\",\"method\":{\"id\":5,\"name\":\"الهيئة المصرية العامة للمساحة\"}}"
        RafeeqTheme(theme = "classic", forceDark = false) {
            androidx.compose.material3.Surface(androidx.compose.ui.Modifier.fillMaxSize()) {
                androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                    eg.rafeeq.app.worship.ui.PrayersScreen(eg.rafeeq.app.core.AppServices(clock = { java.time.Instant.parse("2026-12-30T14:12:00Z") }, store = eg.rafeeq.app.storage.MemoryStore(mapOf(eg.rafeeq.app.worship.ui.WorshipCache.SNAPSHOT_KEY to snap))))
                }
            }
        }
    }
}
