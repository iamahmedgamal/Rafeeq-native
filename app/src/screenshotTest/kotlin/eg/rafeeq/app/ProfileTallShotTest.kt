package eg.rafeeq.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import eg.rafeeq.app.profile.ProfileScreen
import eg.rafeeq.app.profile.ProfileUser
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/**
 * «حسابي» in one frame, whole. The two shots this replaces scrolled the profile by 1750 and 2300 pixels and came out
 * blank — the content ends above that, so both images showed an empty page and proved nothing. A tall frame shows
 * every row at once, including the ones at the bottom (delete, version line, support, the invite-code buttons).
 */
class ProfileTallShotTest {

    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 960, screenHeight = 2600, density = Density.XHIGH)
    )

    private val u = ProfileUser(
        "sample.user@example.com", "uid-sample", "Sample User", "اسم تجريبي", "sample_user",
        "av_1", "default", 90, 3, "", emptyList()
    )

    private val body: @Composable () -> Unit = {
        Box(Modifier.fillMaxSize()) {
            ProfileScreen(
                u, "dark", {}, "medium", {}, "كلاسيك", 5, false, "3.0.0-native-dev", "1",
                unreadSupport = 2, onOpenSupport = {}, message = "تم نسخ كود الدعوة ✓",
                socials = emptyList(), scrollable = false
            )
        }
    }

    @Test
    fun profileWhole() {
        paparazzi.snapshot("acct_profile_whole_light") {
            RafeeqTheme { Surface(Modifier.fillMaxSize()) { body() } }
        }
        paparazzi.snapshot("acct_profile_whole_dark") {
            RafeeqTheme(theme = "classic", forceDark = true) { Surface(Modifier.fillMaxSize()) { body() } }
        }
    }
}
