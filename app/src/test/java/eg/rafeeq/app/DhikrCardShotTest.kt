package eg.rafeeq.app

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import com.android.resources.Density
import eg.rafeeq.app.worship.DhikrCardImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/**
 * The exported dhikr card, rendered from the same bytes the share sheet receives, so what is reviewed here is the
 * file a user would actually send. The PNG is decoded back and drawn, not re-drawn by the preview.
 */
class DhikrCardShotTest {
    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 1080, screenHeight = 1400, density = Density.XXHIGH)
    )

    private val spec = DhikrCardImage.Spec(
        cat = "أذكار الصباح",
        text = "أَصْبَحْنَا وَأَصْبَحَ الْمُلْكُ لِلَّهِ، وَالْحَمْدُ لِلَّهِ، لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ.",
        ref = "رواه مسلم",
        count = 1
    )

    @Test fun dhikrCardLight() = shot("dhikr_card_light", dark = false)

    @Test fun dhikrCardDark() = shot("dhikr_card_dark", dark = true)

    private fun shot(name: String, dark: Boolean) {
        val bytes = DhikrCardImage.render(spec, dark = dark)
        assertTrue("the export must be a PNG", bytes.size > 8 && bytes[0] == 0x89.toByte() && bytes[1] == 'P'.code.toByte())
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        assertEquals("card width", DhikrCardImage.WIDTH, bmp.width)
        assertEquals("height matches the measured layout", DhikrCardImage.height(spec), bmp.height)
        // The card is a share file, not a screen, so the artifact reviewed is the PNG itself at full size:
        // Paparazzi would downscale anything over 1000px to a thumbnail, which is not evidence.
        val out = java.io.File("build/dhikr-card/$name.png").apply { parentFile?.mkdirs() }
        out.writeBytes(bytes)
        paparazzi.snapshot(name) {
            Image(remember { bmp.asImageBitmap() }, contentDescription = null, modifier = Modifier.fillMaxSize())
        }
    }

    private fun Int.px() = (this / 3f).dp
}
