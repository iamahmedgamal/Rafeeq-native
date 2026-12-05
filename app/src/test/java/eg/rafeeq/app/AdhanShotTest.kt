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
import eg.rafeeq.app.worship.Adhan
import org.junit.Rule
import org.junit.Test

/** The adhan choice in the notifications sheet, with the recording picked, light and dark. */
class AdhanShotTest {

    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(
            screenWidth = 960, screenHeight = 1000, density = com.android.resources.Density.XHIGH
        )
    )

    private fun prefs(muezzin: String) = NotifPrefs(
        mapOf("Fajr" to "adhan", "Dhuhr" to "adhan", "Asr" to "silent", "Maghrib" to "adhan", "Isha" to "off"),
        "voice", muezzin, "tone2", true, true, true, true, false,
        QuietHours(true, "23:00", "06:30"),
        emptyMap()
    )
    private val policy = AdvicePolicy(true, 3, true, QuietHours(), emptyMap(), "")

    private fun shot(name: String, dark: Boolean, muezzin: String, shift: Int) = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic", forceDark = dark) {
            Box(Modifier.fillMaxSize().clipToBounds()) {
                Box(Modifier.wrapContentHeight(Alignment.Top, unbounded = true).offset(y = (-shift).dp)) {
                    PfSheetPanel("تنبيهات الصلاة والنغمات", {}, scrollable = false) {
                        NotifSheetBody(prefs(muezzin), policy, null, "", false, false, {})
                    }
                }
            }
        }
    }

    @Test fun adhanSectionLight() = shot("adhan_section_light", false, Adhan.RECORDING.id, 520)
    @Test fun adhanSectionDark() = shot("adhan_section_dark", true, Adhan.RECORDING.id, 520)
    @Test fun chimeSelected() = shot("adhan_section_chime", false, Adhan.CHIME_ONLY, 520)
}
