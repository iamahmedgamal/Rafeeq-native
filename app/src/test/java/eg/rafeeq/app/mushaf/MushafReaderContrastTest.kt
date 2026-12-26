package eg.rafeeq.app.mushaf

import eg.rafeeq.app.ui.theme.contrastRatio
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The reader's two mark colours, measured against the ground they are drawn on (Claude's review, item 14).
 *
 * The star and the accent are the only coloured ink on the page. The star was the app's brass #C9A227 in every mode:
 * 7.18:1 on the night ground and 2.38:1 on the day paper, where it was very nearly invisible. The sepia accent was
 * 4.27:1 - under AA. A number in a comment does not hold that; this does, per mode, against that mode's own ground.
 */
class MushafReaderContrastTest {

    @Test
    fun theStarAndTheAccentClearAaOnTheirOwnGround() {
        for (mode in MushafSettings.ReaderMode.entries) {
            val colors = readerColors(mode)
            val star = contrastRatio(colors.brass, colors.bg)
            val accent = contrastRatio(colors.accentText, colors.bg)
            assertTrue("$mode star must clear 4.5:1, was $star", star >= 4.5f)
            assertTrue("$mode accent must clear 4.5:1, was $accent", accent >= 4.5f)
        }
    }

    @Test
    fun nightKeepsTheAppBrass() {
        val night = readerColors(MushafSettings.ReaderMode.NIGHT)
        assertTrue(
            "night keeps the app's brass, which is 7.18:1 on the night ground",
            night.brass == androidx.compose.ui.graphics.Color(0xFFC9A227)
        )
    }
}
