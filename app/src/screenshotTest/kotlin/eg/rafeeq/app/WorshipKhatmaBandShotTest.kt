package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.android.resources.Density
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.ui.theme.RafeeqTheme
import eg.rafeeq.app.worship.ui.WorshipCache
import org.junit.Rule
import org.junit.Test

/**
 * The khatma card with a reminder set, as a 3x band. A snapshot taller than 1000px is downsized, so the
 * frame stays 960x1000px (320dp wide, 333dp tall) and the screen is scrolled to the card instead.
 */
class WorshipKhatmaBandShotTest {
    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 960, screenHeight = 1000, density = Density.XXHIGH)
    )

    private val snapshotJson = "{\"dateKey\":\"2026-12-05\",\"timezone\":\"Africa/Cairo\"," +
        "\"timings\":{\"Fajr\":\"05:14\",\"Sunrise\":\"06:38\",\"Dhuhr\":\"11:47\"," +
        "\"Asr\":\"14:52\",\"Maghrib\":\"16:56\",\"Isha\":\"18:26\"}," +
        "\"hijri\":\"25-06-1448\",\"dateReadable\":\"5 ديسمبر 2026\"," +
        "\"gov\":\"القاهرة\",\"method\":{\"id\":5,\"name\":\"الهيئة المصرية العامة للمساحة\"}}"

    @Composable private fun screen(scrollPx: Int) {
        Box(Modifier.fillMaxSize().verticalScroll(androidx.compose.foundation.ScrollState(scrollPx))) {
            Box(Modifier.requiredHeight(3000.dp)) {
                eg.rafeeq.app.worship.ui.WorshipScreen(
                    AppServices(store = MemoryStore(mapOf(
                        WorshipCache.SNAPSHOT_KEY to snapshotJson,
                        WorshipCache.KHATMA_DAYS_KEY to "30",
                        WorshipCache.KHATMA_REMIND_KEY to "21:30",
                        WorshipCache.KHATMA_DONE_KEY to "{\"2026-12-03\":true,\"2026-12-04\":true}"
                    ))),
                    eg.rafeeq.app.nav.NavState()
                )
            }
        }
    }

    /** Scrolled so the «خطة الختمة» heading is near the top of the 333dp frame and the reminder row is in it. */
    @Test fun band() {
        paparazzi.snapshot("khatma_band_light") { RafeeqTheme { Surface(Modifier.fillMaxSize()) { screen(1030 * 3) } } }
        paparazzi.snapshot("khatma_band_dark") {
            RafeeqTheme(theme = "classic", forceDark = true) { Surface(Modifier.fillMaxSize()) { screen(1030 * 3) } }
        }
    }

    /** The lower prayer card that lists the times, with its «مواقيت الصلاة» title and clock icon. */
    @Test fun times() {
        for (dp in listOf(300, 420)) {
            paparazzi.snapshot("times_${dp}_light") { RafeeqTheme { Surface(Modifier.fillMaxSize()) { screen(dp * 3) } } }
        }
    }
}
