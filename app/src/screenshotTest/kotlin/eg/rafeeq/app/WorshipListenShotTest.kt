package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.android.resources.Density
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.ui.theme.RafeeqTheme
import eg.rafeeq.app.worship.ui.ListenScreen
import org.junit.Rule
import org.junit.Test

/** The listening card at 320dp, both themes: the heading, the helper line, the surah picker and the three buttons. */
class WorshipListenShotTest {
    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 640, screenHeight = 3400, density = Density.XHIGH)
    )

    private fun both(name: String, c: @Composable () -> Unit) {
        paparazzi.snapshot("${name}_light") { RafeeqTheme { Surface(Modifier.fillMaxSize()) { c() } } }
        paparazzi.snapshot("${name}_dark") { RafeeqTheme(theme = "classic", forceDark = true) { Surface(Modifier.fillMaxSize()) { c() } } }
    }

    @Test fun listen320() = both("listen_320") { ListenScreen(AppServices(store = MemoryStore())) }

    /** The worship screen as it opens, at 320dp: the prayer card, the wird and the rest of the stack. */
    @Test fun worship320() = both("worship_320") {
        eg.rafeeq.app.worship.ui.WorshipScreen(AppServices(store = MemoryStore()), eg.rafeeq.app.nav.NavState())
    }

    /**
     * The prayer card with a day on it. Fixture only - a real store starts empty and the card shows the
     * "not yet" line instead. 12 minutes to the next prayer, so the countdown takes its urgent colour.
     */
    @Test fun worshipData320() {
        val json = "{\"dateKey\":\"2026-12-05\",\"timezone\":\"Africa/Cairo\"," +
            "\"timings\":{\"Fajr\":\"05:14\",\"Sunrise\":\"06:38\",\"Dhuhr\":\"11:47\"," +
            "\"Asr\":\"14:52\",\"Maghrib\":\"16:56\",\"Isha\":\"18:26\"}," +
            "\"hijri\":\"25-06-1448\",\"dateReadable\":\"5 ديسمبر 2026\"," +
            "\"gov\":\"القاهرة\",\"method\":{\"id\":5,\"name\":\"الهيئة المصرية العامة للمساحة\"}}"
        val store = MemoryStore(mapOf(eg.rafeeq.app.worship.ui.WorshipCache.SNAPSHOT_KEY to json))
        both("worship_data_320") {
            eg.rafeeq.app.worship.ui.WorshipScreen(AppServices(store = store), eg.rafeeq.app.nav.NavState())
        }
    }

    /** Both permissions refused: the two amber panels, which are the states a user actually hits. */
    @Test fun worshipDenied320() {
        val json = "{\"dateKey\":\"2026-12-05\",\"timezone\":\"Africa/Cairo\"," +
            "\"timings\":{\"Fajr\":\"05:14\",\"Sunrise\":\"06:38\",\"Dhuhr\":\"11:47\"," +
            "\"Asr\":\"14:52\",\"Maghrib\":\"16:56\",\"Isha\":\"18:26\"}," +
            "\"hijri\":\"25-06-1448\",\"dateReadable\":\"5 ديسمبر 2026\",\"gov\":\"القاهرة\"," +
            "\"method\":{\"id\":5,\"name\":\"الهيئة المصرية العامة للمساحة\"}}"
        val services = AppServices(
            store = MemoryStore(mapOf(eg.rafeeq.app.worship.ui.WorshipCache.SNAPSHOT_KEY to json)),
            location = eg.rafeeq.app.core.FixedLocation(null, permitted = false, state = eg.rafeeq.app.core.PermState.DENIED),
            notifPermission = eg.rafeeq.app.core.FixedNotifPermission(eg.rafeeq.app.core.PermState.DENIED)
        )
        both("worship_denied_320") { eg.rafeeq.app.worship.ui.WorshipScreen(services, eg.rafeeq.app.nav.NavState()) }
    }

    /** The adhkar tab: the search field, the wrapped category chips, and the cards. */
    @Test fun adhkar320() = both("adhkar_320") {
        eg.rafeeq.app.worship.ui.AdhkarScreen(AppServices(store = MemoryStore()))
    }
}
