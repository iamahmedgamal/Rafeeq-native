package eg.rafeeq.app

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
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
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 1080, screenHeight = 1200, density = Density.XXHIGH)
    )

    private val spec = DhikrCardImage.Spec(
        cat = "أذكار الصباح",
        text = "أَصْبَحْنَا وَأَصْبَحَ الْمُلْكُ لِلَّهِ، وَالْحَمْدُ لِلَّهِ، لَا إِلَهَ إِلَّا اللَّهُ وَحْدَهُ لَا شَرِيكَ لَهُ.",
        ref = "رواه مسلم",
        count = 3
    )

    @Test fun dhikrCard() {
        val bytes = DhikrCardImage.render(spec)
        assertTrue("the export must be a PNG", bytes.size > 8 && bytes[0] == 0x89.toByte() && bytes[1] == 'P'.code.toByte())
        val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        // Legacy's card is a fixed square (studioCardImage.js format 1080x1080), not a strip that grows with text.
        assertEquals("card width", DhikrCardImage.WIDTH, bmp.width)
        assertEquals("card height", DhikrCardImage.HEIGHT, bmp.height)
        // The devotional skin is a dark gradient: the top-left pixel is the start colour, not paper.
        val corner = bmp.getPixel(4, 4)
        assertTrue("devotional gradient at the corner", channel(corner, 1) > 0x20 && channel(corner, 1) < 0x40)
        // The inner hairline sits at x=36; the accent is lighter than the gradient behind it.
        assertTrue("border stroke drawn", luminance(bmp.getPixel(36, 540)) > luminance(bmp.getPixel(30, 540)))
        // The dhikr itself has to be on the card: cream ink somewhere in the body band.
        var ink = 0
        for (y in 200 until 700 step 4) for (x in 200 until 880 step 4) {
            if (luminance(bmp.getPixel(x, y)) > 0xC0) ink++
        }
        assertTrue("body text drawn, found $ink light samples", ink > 20)
        // The card is a share file, not a screen, so the artifact reviewed is the PNG itself at full size.
        java.io.File("build/dhikr-card/dhikr_card.png").apply { parentFile?.mkdirs() }.writeBytes(bytes)
        paparazzi.snapshot("dhikr_card") {
            Image(remember { bmp.asImageBitmap() }, contentDescription = null, modifier = Modifier.fillMaxSize())
        }
    }

    private fun channel(c: Int, i: Int) = (c shr (8 * i)) and 0xFF
    private fun luminance(c: Int) = (channel(c, 0) * 0.299 + channel(c, 1) * 0.587 + channel(c, 2) * 0.114)
}
