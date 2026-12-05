package eg.rafeeq.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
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
 * The quiet-hours row of the notification sheet at 320dp: "من 23:00 لحد 06:30", the two times a parent reads
 * back. The smart-notification cards are left out of this fixture so the row lands inside one screen instead of
 * being shrunk into illegibility.
 */
class BidiNotifShotTest {

    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 640, screenHeight = 2000, density = com.android.resources.Density.XHIGH
        )
    )

    private val prefs = NotifPrefs(
        mapOf("Fajr" to "adhan", "Dhuhr" to "adhan", "Asr" to "silent", "Maghrib" to "adhan", "Isha" to "off"),
        "voice", "cairo_abdulbasit", "tone2", true, true, true, true, false,
        QuietHours(true, "23:00", "06:30"),
        emptyMap()
    )
    private val policy = AdvicePolicy(true, 3, true, QuietHours(), emptyMap(), "")

    private fun shot(name: String, dark: Boolean, shift: Int) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            Box(Modifier.fillMaxSize().clipToBounds()) {
                Box(Modifier.wrapContentHeight(Alignment.Top, unbounded = true).offset(y = (-shift).dp)) {
                    PfSheetPanel("تنبيهات الصلاة والنغمات", {}, scrollable = false) {
                        NotifSheetBody(prefs, policy, null, "", false, false, {})
                    }
                }
            }
        }
    }

    @Test fun quietHours320() = shot("bidi_quiet_320", false, 1780)
    @Test fun quietHours320Dark() = shot("bidi_quiet_320_dark", true, 1780)
}
