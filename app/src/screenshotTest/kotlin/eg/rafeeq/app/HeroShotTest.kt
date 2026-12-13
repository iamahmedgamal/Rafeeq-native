package eg.rafeeq.app
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.worship.PrayerDay
import eg.rafeeq.app.worship.WorshipHelpers
import eg.rafeeq.app.ui.home.PrayerHero
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test
import java.time.Instant

/** Test-source fixture only: never in the main source set, so a release build cannot show sample times. */
object PrayerFixture {
    val day = PrayerDay("2026-12-04", "Africa/Cairo", mapOf("Fajr" to "05:09", "Dhuhr" to "11:55", "Asr" to "14:42", "Maghrib" to "17:03", "Isha" to "18:25"))
    fun at(iso: String) = WorshipHelpers.getDatedPrayerState(day, null, Instant.parse(iso))
}
class HeroNarrowTest {
    // 640x1200 px at 320 dpi = 320dp x 600dp
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 640, screenHeight = 1200, xdpi = 320, ydpi = 320, density = com.android.resources.Density.XHIGH))
    @Test fun narrow() { paparazzi.snapshot { RafeeqTheme { Column(Modifier.padding(16.dp)) { PrayerHero(PrayerFixture.at("2026-12-04T12:00:00Z"), "القاهرة") } } } }
    @Test fun narrowDark() { paparazzi.snapshot { RafeeqTheme(theme = "classic", forceDark = true) { Column(Modifier.padding(16.dp)) { PrayerHero(PrayerFixture.at("2026-12-04T12:00:00Z"), "القاهرة") } } } }
    @Test fun empty() { paparazzi.snapshot { RafeeqTheme { Column(Modifier.padding(16.dp)) { PrayerHero(null, null) } } } }
}
