package eg.rafeeq.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import eg.rafeeq.app.profile.EditProfileBody
import eg.rafeeq.app.profile.PfSheetPanel
import eg.rafeeq.app.profile.ProfileDraft
import eg.rafeeq.app.profile.ProfileScreen
import eg.rafeeq.app.profile.ProfileUser
import eg.rafeeq.app.profile.ThemesSheetBody
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test

/**
 * The account surfaces at 3x, light and dark, framed at 960x1000 so nothing is downsized: the profile as a signed-in
 * person sees it, its bottom half where the delete row and the version line live, the edit sheet, the Pro block and
 * the themes sheet. Sample values live in this test only.
 */
class AccountReviewShotTest {

    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 960, screenHeight = 1000, density = Density.XHIGH)
    )

    private val u = ProfileUser(
        "sample.user@example.com", "uid-sample", "Sample User", "اسم تجريبي", "sample_user",
        "av_1", "default", 90, 3, "", emptyList()
    )

    private fun both(name: String, shift: Int = 0, c: @Composable () -> Unit) {
        val body: @Composable () -> Unit = {
            Box(Modifier.fillMaxSize().clipToBounds()) {
                Box(Modifier.wrapContentHeight(Alignment.Top, unbounded = true).offset(y = (-shift).dp)) { c() }
            }
        }
        paparazzi.snapshot("${name}_light") { RafeeqTheme { Surface(Modifier.fillMaxSize()) { body() } } }
        paparazzi.snapshot("${name}_dark") { RafeeqTheme(theme = "classic", forceDark = true) { Surface(Modifier.fillMaxSize()) { body() } } }
    }

    private fun profile(scrollable: Boolean = false) = @Composable {
        ProfileScreen(
            u, "dark", {}, "medium", {}, "كلاسيك", 5, false, "3.0.0-native-dev", "1",
            unreadSupport = 2, onOpenSupport = {}, message = "تم نسخ كود الدعوة ✓",
            socials = emptyList(), scrollable = scrollable
        )
    }

    @Test fun profileTop() = both("acct_profile_top") { profile()() }
    @Test fun profileHaptic() = both("acct_profile_haptic", 320) { profile()() }
    @Test fun profileMiddle() = both("acct_profile_middle", 900) { profile()() }
    @Test fun profileDelete() = both("acct_profile_delete", 1420) { profile()() }
    @Test fun profileBottom() = both("acct_profile_bottom", 1750) { profile()() }
    @Test fun profileEnd() = both("acct_profile_end", 2300) { profile()() }
    @Test fun editProfile() = both("acct_edit") {
        PfSheetPanel("تعديل البروفايل", {}, scrollable = false) {
            EditProfileBody(ProfileDraft("اسم تجريبي", "sample_user", "av_1", "default", "unspecified", ""), false, false, "") {}
        }
    }
    @Test fun proTools() = both("acct_pro", 700) {
        ProfileScreen(
            u, "dark", {}, "medium", {}, "كلاسيك", 5, false, "3.0.0-native-dev", "1", unreadSupport = 0,
            accountTools = {
                eg.rafeeq.app.pro.ui.ProBanner(isPro = false, loading = false, upsellEnabled = true, onClick = {})
                eg.rafeeq.app.pro.ui.SubscriptionCard(status = null, loading = false, viaFamily = false)
                eg.rafeeq.app.pro.ui.RewardsCenter(authorized = false)
            }, scrollable = false
        )
    }
    @Test fun themes() = both("acct_themes") {
        PfSheetPanel("ثيمات الألوان", {}, scrollable = false) {
            ThemesSheetBody("emerald_calm", false, emptySet(), "هذه السمة متاحة للمشتركين فقط.", {}, {})
        }
    }
}
