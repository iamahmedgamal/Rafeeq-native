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
            "night matrix must be the explicit pinned matrix, not a postConcat chain",
            settings.contains("nightMatrixValues") &&
                !settings.contains("postConcat(hueRotateMatrix")
        )
        // 73651db3 regression: page 604 rendered light cyan (159,255,255)
        // with white ink. Pin the actual transform, not the source text:
        // paper white must land on #091D20 and ink black near-white.
        val store = object : MushafKeyValue {
            private val map = mutableMapOf<String, String>()
            override fun get(key: String): String? = map[key]
            override fun set(key: String, value: String) { map[key] = value }
            override fun remove(key: String) { map.remove(key) }
        }
        val values = MushafSettings(store).nightMatrixValues(1f)
        val paper = transformArgbWithMatrix(values, 0xFFFFFFFF.toInt())
        assertTrue(
            "night paper must be #091D20, was $paper",
            kotlin.math.abs(paper.red - 0x09 / 255f) < 0.01f &&
                kotlin.math.abs(paper.green - 0x1D / 255f) < 0.01f &&
                kotlin.math.abs(paper.blue - 0x20 / 255f) < 0.01f
        )
        val ink = transformArgbWithMatrix(values, 0xFF000000.toInt())
        assertTrue("night ink must stay near-white, was $ink", luminance(ink) > 0.9f)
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
        // Grid tiles wrap to two lines and, since 21 Dec, also carry a 24dp icon above the label: their sides went
        // 6dp -> 8dp with that icon, and the tile is 72dp tall so the icon and two lines fit. The single-line chip
        // keeps the 16dp Ahmed asked for («الخط زنق في البلاطة» was the single-line label against the pill edge),
        // so the guard now reads the icon tile's value and still refuses anything tighter on the one-line chip.
        assertTrue("TChip sides must stay 16dp on the single-line chip", ui.contains("horizontal = if (maxLines > 1) 8.dp else 16.dp"))
        // Muse, 2026-12-17: the chip is a 48dp touch target; it was 44. The 16dp sides stay.
        assertTrue("TChip must keep a 48dp minimum height", ui.contains("heightIn(min = 48.dp)"))
        val metro = source("eg/rafeeq/app/transit/ui/MetroTab.kt")
        assertTrue(
            "calc chip must answer even with no route chosen",
            metro.contains("panel == \"calc\" && route == null")
        )
    }
}
