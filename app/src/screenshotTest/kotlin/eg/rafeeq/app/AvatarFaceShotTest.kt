package eg.rafeeq.app

import android.graphics.Bitmap
import android.util.Base64
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import eg.rafeeq.app.community.ui.AvatarView
import eg.rafeeq.app.profile.LocalProfileCatalog
import eg.rafeeq.app.profile.ProfileAssetsLogic
import eg.rafeeq.app.profile.ProfileCatalog
import eg.rafeeq.app.ui.theme.RafeeqTheme
import org.junit.Rule
import org.junit.Test
import java.io.ByteArrayOutputStream

/**
 * The three faces an avatar value can draw, side by side, so the one that was broken is visible rather than argued.
 *
 * Left to right: a built-in avatar (its glyph), a custom avatar whose image this device has, and a custom/studio
 * value whose image this device does NOT have. The third used to be drawn as av_1 — a cat — because the lookup
 * fell back to the first built-in; it is a neutral person mark now.
 *
 * Recording: `./gradlew :app:recordPaparazziDebug -Ppaparazzi=true` (the shots are out of CI by Ahmed's decision;
 * they compile in every run, which is the compile signal, and are rendered on demand).
 */
class AvatarFaceShotTest {

    @get:Rule val paparazzi = Paparazzi(deviceConfig = DeviceConfig.PIXEL_5)

    private fun dataUriJpeg(width: Int, height: Int, color: Int): String {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }
        val out = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.JPEG, 80, out)
        return "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    // A getter, not an initialiser: a property initialiser runs while the test instance is built, before the
    // Paparazzi rule has started layoutlib, and Bitmap.createBitmap returns null there (NPE at this line in
    // avatar-shot #10). The same call inside the snapshot body is the one that works.
    private val custom: String get() = dataUriJpeg(128, 128, 0xFFB45309.toInt())

    private fun catalogWith(image: String): ProfileCatalog = ProfileCatalog(
        listOf(
            ProfileAssetsLogic.StudioAsset(
                id = "studio_face", name = "صورة الاستوديو", kind = "avatar", access = "free",
                image = image, enabled = true,
            ),
        ),
        emptyList(),
    )

    private fun shots(name: String, catalog: ProfileCatalog, values: List<String?>) {
        val row: @Composable () -> Unit = {
            CompositionLocalProvider(LocalProfileCatalog provides catalog) {
                Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    values.forEach { v -> Box(Modifier.size(64.dp)) { AvatarView(v, "default", size = "lg") } }
                }
            }
        }
        paparazzi.snapshot("${name}_light") { RafeeqTheme { row() } }
        paparazzi.snapshot("${name}_dark") { RafeeqTheme(theme = "classic", forceDark = true) { row() } }
    }

    /** No pack on this device: the built-in glyph, the custom JPEG (its own data URI carries the image), and the miss. */
    @Test fun withoutThePacks() = shots(
        "avatar_faces_nopack",
        ProfileCatalog.EMPTY,
        listOf("av_5", custom, "studio_face", null, ""),
    )

    /** With the pack: the studio avatar draws its published image instead of a placeholder. */
    @Test fun withThePacks() = shots(
        "avatar_faces_pack",
        catalogWith(dataUriJpeg(128, 128, 0xFF0B3B3A.toInt())),
        listOf("studio_face", "av_1", custom),
    )
}
