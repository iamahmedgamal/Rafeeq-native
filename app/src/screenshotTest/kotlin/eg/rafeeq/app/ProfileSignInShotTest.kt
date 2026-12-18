package eg.rafeeq.app

import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import com.android.resources.Density
import eg.rafeeq.app.profile.ProfileScreen
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/** The signed-out card on the profile screen in its three states: idle, mid sign-in, and refused. */
class ProfileSignInShotTest {

    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 786, screenHeight = 1000, density = Density.XHIGH)
    )

    private fun shot(name: String, busy: Boolean = false, error: String = "") = paparazzi.snapshot(name) {
        RafeeqTheme(theme = "classic") {
            Surface(Modifier.fillMaxSize()) {
                ProfileScreen(
                    user = null, themeMode = "light", onThemeMode = {}, hapticLevel = "medium", onHaptic = {},
                    themeName = "كلاسيك", prayersOn = 5, silentAdhan = false,
                    versionName = "3.0.0-native-dev", buildNo = "1",
                    gBusy = busy, signInError = error
                )
            }
        }
    }

    @Test fun idle() = shot("profile_signin_idle")

    @Test fun busy() = shot("profile_signin_busy", busy = true)

    @Test fun refused() = shot("profile_signin_error", error = "الدخول بجوجل ما تمش. جرّب تاني.")

    /** Signed in, rewards off: no points row, no tier, no invite count, and no points promise in the share text. */
    @Test fun signedInWithRewardsHidden() = paparazzi.snapshot("profile_signedin_norewards") {
        RafeeqTheme(theme = "classic") {
            Surface(Modifier.fillMaxSize()) {
                ProfileScreen(
                    user = eg.rafeeq.app.profile.ProfileUser(email = "ahmed@example.com", uid = "uid-1", displayName = "أحمد"),
                    themeMode = "light", onThemeMode = {}, hapticLevel = "medium", onHaptic = {},
                    themeName = "كلاسيك", prayersOn = 5, silentAdhan = false,
                    versionName = "3.0.0-native-dev", buildNo = "1", rewardsLive = false
                )
            }
        }
    }
}
