package eg.rafeeq.app

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.background
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.profile.AdvicePolicy
import eg.rafeeq.app.profile.NotifPrefs
import eg.rafeeq.app.profile.NotifSheetBody
import eg.rafeeq.app.profile.PfSheetPanel
import eg.rafeeq.app.profile.QuietHours
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/**
 * The bidi sites main asked to see rather than only assert, rendered at 320dp in light and dark:
 * the quiet-hours times in the notification sheet.
 */
class BidiRenderShotTest {

    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 640, screenHeight = 2600, density = com.android.resources.Density.XHIGH
        )
    )

    private val prefs = NotifPrefs(
        mapOf("Fajr" to "adhan", "Dhuhr" to "adhan", "Asr" to "silent", "Maghrib" to "adhan", "Isha" to "off"),
        "voice", "cairo_abdulbasit", "tone2", true, true, true, true, false,
        QuietHours(true, "23:00", "06:30"),
        mapOf("smartAdhkar" to "sound", "smartFasting" to "silent", "smartServices" to "off", "smartFamily" to "off", "smartGeneral" to "silent")
    )
    private val policy = AdvicePolicy(true, 3, true, QuietHours(), mapOf("smartAdhkar" to "silent", "smartFasting" to "silent", "smartServices" to "off", "smartFamily" to "off", "smartGeneral" to "off"), "")

    private fun notifShot(name: String, dark: Boolean) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            PfSheetPanel("تنبيهات الصلاة والنغمات", {}, scrollable = false) {
                NotifSheetBody(prefs, policy, null, "", false, false, {})
            }
        }
    }

    @Test fun notif320() = notifShot("bidi_notif_320", false)
    @Test fun notif320Dark() = notifShot("bidi_notif_320_dark", true)
}
