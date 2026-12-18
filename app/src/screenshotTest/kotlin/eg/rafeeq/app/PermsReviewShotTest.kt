package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import eg.rafeeq.app.core.PermState
import eg.rafeeq.app.tutorial.FirstRunPermissions
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/** The first-run permissions screen at 393dp, nothing granted and everything granted. */
class PermsReviewShotTest {

    @get:Rule val paparazzi = Paparazzi(
        // 393dp at 2x; Paparazzi downsizes anything over 1000px, so 3x would arrive shrunk
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 786, screenHeight = 1000, density = Density.XHIGH)
    )

    private fun shot(name: String, dark: Boolean, loc: PermState, notif: PermState, battery: Boolean?) =
        paparazzi.snapshot(name) {
            RafeeqTheme(theme = "classic", forceDark = dark) {
                FirstRunPermissions(loc = loc, notif = notif, batteryOk = battery)
            }
        }

    @Test fun nothingGranted() = shot("perms_none", false, PermState.UNKNOWN, PermState.UNKNOWN, false)
    @Test fun allGranted() = shot("perms_all", false, PermState.GRANTED, PermState.GRANTED, true)
    @Test fun oneRefused() = shot("perms_refused", false, PermState.DENIED, PermState.GRANTED, false)
    @Test fun nothingGrantedDark() = shot("perms_none_dark", true, PermState.UNKNOWN, PermState.UNKNOWN, false)
}
