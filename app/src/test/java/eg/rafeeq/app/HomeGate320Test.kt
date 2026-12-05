package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import eg.rafeeq.app.ui.home.*
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test
import java.time.Instant
import java.util.Date

/**
 * Home at 320dp, on a device tall enough to show whether the last card clears the bottom bar under the gate state: health features on, pro badge, two unread support messages, a real month
 * total. Home320Test renders the same state at 320dp, so the two are comparable; the earlier pair of shot classes
 * passed different flags and could not be compared.
 */
class HomeGate320Test {
    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 640, screenHeight = 1400, density = Density.XHIGH))
    private val now = Date.from(Instant.parse("2026-12-04T12:00:00Z"))
    private val prayer = eg.rafeeq.app.worship.WorshipHelpers.getDatedPrayerState(
        eg.rafeeq.app.worship.PrayerDay("2026-12-04", "Africa/Cairo", mapOf("Fajr" to "05:09", "Dhuhr" to "11:55", "Asr" to "14:42", "Maghrib" to "17:03", "Isha" to "18:25")),
        null, Instant.parse("2026-12-04T12:00:00Z")
    )

    private fun shot(name: String, dark: Boolean, scrollTo: Int = 0) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            HomeScreen(
                homeCards(true), prayer = prayer, prayerPlace = "القاهرة", healthFeatures = true,
                proBadge = "عضو مميز", unreadSupport = 2, expensesThisMonth = "1,240.50 ج.م",
                expensesIsPlaceholder = false, now = now, startScrollPx = scrollTo
            )
        }
    }

    @Test fun gate320() = shot("gate_home_320", false)
    @Test fun gate320Dark() = shot("gate_home_320_dark", true)
    /** Scrolled to the end: the question is whether the last card clears the bottom bar. */
    @Test fun gate320End() = shot("gate_home_320_end", false, scrollTo = 1400)
    @Test fun gate320EndDark() = shot("gate_home_320_end_dark", true, scrollTo = 1400)
}
