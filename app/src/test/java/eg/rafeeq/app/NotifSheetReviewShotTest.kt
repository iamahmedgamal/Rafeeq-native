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
import com.android.resources.Density
import eg.rafeeq.app.profile.AdvicePolicy
import eg.rafeeq.app.profile.NotifPrefs
import eg.rafeeq.app.profile.NotifSheetBody
import eg.rafeeq.app.profile.PfSheetPanel
import eg.rafeeq.app.profile.QuietHours
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/**
 * The notifications sheet after the adhan and the custom tones were removed: the five prayer rows, the alert style
 * and the vibration row are what is left above the smart reminders. Framed at 960x1000 and scrolled, because a
 * frame over 1000px is downsized and the strings stop being legible.
 */
class NotifSheetReviewShotTest {

    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 960, screenHeight = 1000, density = Density.XHIGH)
    )

    private val prefs = NotifPrefs(
        mapOf("Fajr" to "adhan", "Dhuhr" to "adhan", "Asr" to "silent", "Maghrib" to "adhan", "Isha" to "off"),
        "voice", "cairo_abdulbasit", "default", true, true, true, true, false,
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

    @Test fun topLight() = shot("notif_top_light", false, 0)
    @Test fun topDark() = shot("notif_top_dark", true, 0)
    @Test fun afterPrayersLight() = shot("notif_after_prayers_light", false, 380)
}
