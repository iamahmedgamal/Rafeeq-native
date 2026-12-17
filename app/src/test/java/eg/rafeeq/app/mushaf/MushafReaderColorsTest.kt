package eg.rafeeq.app.mushaf

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards for Ahmed's 2026-12-14 Mushaf report («النصوص داخلة في بعض» on
 * Al-Fatiha / «كمّل من هنا») and the transport tile squeeze. The reader
 * overlays the worship tab, so its background must be opaque in every
 * mode with ink that contrasts it; the ayah list must stay a bounded
 * strip, never an equal split with the page.
 */
class MushafReaderColorsTest {

    private fun luminance(c: androidx.compose.ui.graphics.Color): Float =
        0.2126f * c.red + 0.7152f * c.green + 0.0722f * c.blue

    @Test
    fun readerBackgroundIsOpaqueAndInkContrastsInEveryMode() {
        for (mode in MushafSettings.ReaderMode.entries) {
            val colors = readerColors(mode)
            assertTrue("$mode bg must be opaque", colors.bg.alpha == 1f)
            assertTrue(
                "$mode ink must contrast its bg",
                kotlin.math.abs(luminance(colors.bg) - luminance(colors.ink)) > 0.5f
            )
        }
        // Night is the default mode: dark page, light ink.
        val night = readerColors(MushafSettings.ReaderMode.NIGHT)
        assertTrue(luminance(night.bg) < 0.2f)
        assertTrue(luminance(night.ink) > 0.7f)
        // Ahmed, 2026-12-17: night ground is the app dark surface
        // #091D20, never pure black (that was the invert+contrast clamp,
        // measured #000000 on device screenshots in the dark theme).
        assertTrue(
            "night bg must be #091D20, not pure black",
            night.bg == androidx.compose.ui.graphics.Color(0xFF091D20)
        )
        val settings = source("eg/rafeeq/app/mushaf/MushafSettings.kt")
        assertTrue(
            "night matrix must lift the floor to #091D20",
            settings.contains("nightFloorMatrix") &&
                settings.contains("0x09f") && settings.contains("0x1Df") &&
                settings.contains("0x20f")
        )
    }

    private fun source(path: String): String {
        val roots = listOf("src/main/java", "app/src/main/java")
        val root = roots.map { File(it) }.firstOrNull { it.isDirectory }
            ?: error("no main source root found from ${File("").absolutePath}")
        return File(root, path).readText()
    }

    @Test
    fun readerPaintsOpaqueSurfaceAndAyahListStaysBounded() {
        val screen = source("eg/rafeeq/app/mushaf/MushafReaderScreen.kt")
        assertTrue("reader must paint an opaque Surface", screen.contains("color = colors.bg"))
        assertTrue("ayah list must be height-bounded", screen.contains("heightIn(max = 160.dp)"))
        assertTrue(
            "page turning must be reachable from the control strip",
            screen.contains("reader.previousPage()") && screen.contains("reader.nextPage()")
        )
    }

    @Test
    fun transportTilesKeepBreathingPadding() {
        val ui = source("eg/rafeeq/app/transit/ui/TransitUi.kt")
        // Grid tiles wrap to two lines and take 6dp sides; single-line chips keep 16dp.
        assertTrue("TChip sides must stay 16dp", ui.contains("horizontal = if (maxLines > 1) 6.dp else 16.dp"))
        // Muse, 2026-12-17: the chip is a 48dp touch target; it was 44. The 16dp sides stay.
        assertTrue("TChip must keep a 48dp minimum height", ui.contains("heightIn(min = 48.dp)"))
        val metro = source("eg/rafeeq/app/transit/ui/MetroTab.kt")
        assertTrue(
            "calc chip must answer even with no route chosen",
            metro.contains("panel == \"calc\" && route == null")
        )
    }
}
