package eg.rafeeq.app

import android.graphics.Bitmap
import android.util.Base64
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.profile.LocalProfileCatalog
import eg.rafeeq.app.profile.ProfileAssetsLogic
import eg.rafeeq.app.profile.ProfileCatalog
import eg.rafeeq.app.profile.ProfileScreen
import eg.rafeeq.app.profile.ProfileUser
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test
import java.io.ByteArrayOutputStream

/**
 * Proof that the appearance a member picks reaches the account header.
 *
 * Two things were broken apart: the sheet saved avatarId/frameId/backgroundId, and the header was built from
 * the sign-in alone (ProfileLane.kt:34), so the header always drew av_1 on the plain brand panel. The first
 * half is proven by parity.profile.ProfileUserMergeTest; this frame proves the second — a user whose profile
 * carries a studio background and a studio avatar is drawn with them.
 *
 * The image is generated here (a flat JPEG) so the test carries no asset and no network.
 */
class ProfileHeaderStudioShotTest {

    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 2300))

    private fun dataUriJpeg(width: Int, height: Int, color: Int): String {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
        return "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun catalog(): ProfileCatalog {
        val background = ProfileAssetsLogic.StudioAsset(
            id = "studio_night", name = "خلفية الليل", kind = "background", access = "free",
            image = dataUriJpeg(480, 160, 0xFF0B3B3A.toInt()), enabled = true,
        )
        val avatar = ProfileAssetsLogic.StudioAsset(
            id = "studio_face", name = "صورة الاستوديو", kind = "avatar", access = "free",
            image = dataUriJpeg(128, 128, 0xFFE4F2EE.toInt()), enabled = true,
        )
        return ProfileCatalog(listOf(background, avatar), emptyList())
    }

    private val user = ProfileUser(
        email = "sample.user@example.com", uid = "uid-sample", displayName = "Sample User",
        communityName = "اسم تجريبي", username = "sample_user",
        avatarId = "studio_face", frameId = "default", points = 90, referralsCount = 3,
        referralCode = "", badges = emptyList(), backgroundId = "studio_night",
    )

    private fun both(name: String, c: @Composable () -> Unit) {
        val frame: @Composable () -> Unit = {
            CompositionLocalProvider(LocalProfileCatalog provides catalog()) {
                Box(Modifier.fillMaxSize().clipToBounds()) { c() }
            }
        }
        paparazzi.snapshot("${name}_light") { RafeeqTheme { androidx.compose.material3.Surface(Modifier.fillMaxSize()) { frame() } } }
        paparazzi.snapshot("${name}_dark") { RafeeqTheme(theme = "classic", forceDark = true) { androidx.compose.material3.Surface(Modifier.fillMaxSize()) { frame() } } }
    }

    @Test fun headerShowsTheStudioBackgroundAndAvatar() = both("pf_header_studio") {
        ProfileScreen(
            user, "dark", {}, "medium", {}, "كلاسيك", 5, false, "2.11.1", "1",
            unreadSupport = 0, scrollable = false,
        )
    }
}
