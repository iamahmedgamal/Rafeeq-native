package eg.rafeeq.app

import android.graphics.Bitmap
import android.util.Base64
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.profile.EditProfileBody
import eg.rafeeq.app.profile.LocalProfileCatalog
import eg.rafeeq.app.profile.PfSheetPanel
import eg.rafeeq.app.profile.ProfileAssetsLogic
import eg.rafeeq.app.profile.ProfileCatalog
import eg.rafeeq.app.profile.ProfileDraft
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test
import java.io.ByteArrayOutputStream

/**
 * The edit sheet with a published studio catalog: the studio avatars, the studio frames, the backgrounds
 * and the dashboard's custom avatar, all in the order the web renders them.
 *
 * The images are generated here, so the frame carries no asset and no network. A build whose packs are
 * empty draws the same sheet without those three sections — this is what the member sees once the
 * dashboard publishes.
 */
class ProfileEditStudioShotTest {

    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5.copy(screenHeight = 2300))

    private fun dataUriJpeg(width: Int, height: Int, color: Int): String {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
        return "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    private fun catalog(): ProfileCatalog {
        val assets = listOf(
            ProfileAssetsLogic.StudioAsset("studio_face", "وجه الاستوديو", "avatar", "free", dataUriJpeg(128, 128, 0xFFE4F2EE.toInt()), true),
            ProfileAssetsLogic.StudioAsset("studio_gold_face", "وجه ذهبي", "avatar", "pro", dataUriJpeg(128, 128, 0xFFFEF3C7.toInt()), true),
            ProfileAssetsLogic.StudioAsset("studio_frame", "إطار النيل", "frame", "free", dataUriJpeg(160, 160, 0xFF168B78.toInt()), true),
            ProfileAssetsLogic.StudioAsset("studio_night", "خلفية الليل", "background", "free", dataUriJpeg(480, 160, 0xFF0B3B3A.toInt()), true),
            ProfileAssetsLogic.StudioAsset("studio_dawn", "خلفية الفجر", "background", "pro", dataUriJpeg(480, 160, 0xFF8A6A2B.toInt()), true),
        )
        val custom = listOf(ProfileAssetsLogic.CustomAvatar(dataUriJpeg(96, 96, 0xFF123F46.toInt()), true))
        return ProfileCatalog(assets, custom)
    }

    private fun shot(name: String, shift: Int = 0) {
        val content: @Composable () -> Unit = {
            CompositionLocalProvider(LocalProfileCatalog provides catalog()) {
                Box(Modifier.fillMaxSize().clipToBounds()) {
                    Box(Modifier.fillMaxSize().offset(y = (-shift).dp)) {
                        PfSheetPanel("تعديل البروفايل", {}, scrollable = false) {
                            EditProfileBody(
                                ProfileDraft("اسم تجريبي", "sample_user", "studio_face", "studio_frame", "unspecified", "", "studio_night"),
                                isPro = true, busy = false, message = "", onSave = {},
                            ) {}
                        }
                    }
                }
            }
        }
        paparazzi.snapshot("${name}_light") { RafeeqTheme { androidx.compose.material3.Surface(Modifier.fillMaxSize()) { content() } } }
        paparazzi.snapshot("${name}_dark") { RafeeqTheme(theme = "classic", forceDark = true) { androidx.compose.material3.Surface(Modifier.fillMaxSize()) { content() } } }
    }

    @Test fun studioSectionsTop() = shot("pf_edit_studio_top")
    @Test fun studioSectionsMiddle() = shot("pf_edit_studio_mid", 620)
    @Test fun studioSectionsBottom() = shot("pf_edit_studio_bottom", 1240)
}
