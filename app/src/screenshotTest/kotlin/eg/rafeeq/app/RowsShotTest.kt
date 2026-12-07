package eg.rafeeq.app
import androidx.compose.foundation.layout.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.ui.home.*
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test
class RowsShotTest {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 2300))
    // test fixtures only
    private val rows = TodayRows(NextVaccine("آدم", 3), NextMed("فيتامين د", "حبة"), NextTrip("الإسكندرية"))
    @Test fun rowsLight() { paparazzi.snapshot { RafeeqTheme { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PrayerHero(PrayerFixture.at("2026-12-04T12:00:00Z"), "القاهرة", rows = rows); PrayerHero(null, null, showPrayer = false, rows = TodayRows(vaccine = NextVaccine("ليلى", 1))); WirdResumeCard(302, "الكهف", 45) } } } }
    @Test fun rowsDark() { paparazzi.snapshot { RafeeqTheme(theme = "classic", forceDark = true) { Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PrayerHero(PrayerFixture.at("2026-12-04T12:00:00Z"), "القاهرة", rows = rows); WirdResumeCard(302, null) } } } }
}
