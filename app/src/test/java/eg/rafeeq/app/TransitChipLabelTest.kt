package eg.rafeeq.app

import eg.rafeeq.app.ui.EdgeClearance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * «مفيش «…» تحت أي حال» (main, 23 Dec, run 837).
 *
 * The LRT/monorail calculator draws its three line chips in one row of equal weights, which leaves each chip about
 * 72dp of text. Every chip label was one line with `softWrap = false` and `TextOverflow.Ellipsis`, so the device drew
 * «قطار العا…», «مونوريل …» and «مونوريل غ…» while the accessibility tree held the full names. The names were never
 * missing - only the drawing cut them.
 *
 * Two shapes are refused here by name: a kit label that can only ever be one line, and an LRT chip that does not ask
 * for the lines its name needs. The fare chip's reserve is asserted too: it is the first child of a row that starts
 * at the physical right, and the floating pill stands there.
 */
class TransitChipLabelTest {

    private fun src(path: String) = File(path).readText()

    @Test
    fun `the kit label can wrap when a control asks for more than one line`() {
        val kit = src("src/main/java/eg/rafeeq/app/ui/kit/Kit.kt")
        assertTrue(
            "RfAction must take labelMaxLines, or a chip can never show a two-line name",
            kit.contains("labelMaxLines: Int = 1"),
        )
        // The unconditional single line is what cut the names: maxLines and softWrap now follow the parameter.
        assertFalse(
            "the label may not be forced to one non-wrapping line",
            kit.contains("softWrap = false,\n                overflow = TextOverflow.Ellipsis"),
        )
        assertTrue(kit.contains("val wraps = labelMaxLines > 1"))
        assertTrue(kit.contains("overflow = if (wraps) TextOverflow.Clip else TextOverflow.Ellipsis"))
    }

    @Test
    fun `the three LRT chips ask for as many lines as their names need`() {
        val rail = src("src/main/java/eg/rafeeq/app/transit/ui/RailCalcTabs.kt")
        assertTrue(
            "the LRT line chips must pass labelMaxLines",
            rail.contains("labelMaxLines = Int.MAX_VALUE"),
        )
        assertTrue(
            "TChip must carry the parameter through to the kit control",
            src("src/main/java/eg/rafeeq/app/transit/ui/TransitUi.kt").contains("labelMaxLines = labelMaxLines"),
        )
    }

    @Test
    fun `the fare chip keeps the floating pill's width clear`() {
        assertEquals(72f, EdgeClearance.FAB_END_RESERVE_DP, 0f)
        val rail = src("src/main/java/eg/rafeeq/app/transit/ui/RailCalcTabs.kt")
        assertTrue(
            "the fare row is fixed, so it reserves the pill's width on the physical right",
            rail.contains("absolutePadding(right = eg.rafeeq.app.ui.EdgeClearance.FAB_END_RESERVE_DP.dp)"),
        )
        // padding(end=) is the physical LEFT in Arabic - the mistake that left the transit source line under the
        // button in the frame even though the code looked reserved.
        assertFalse(
            "no reserve in this file may use padding(end =) for the pill",
            rail.contains("padding(end = eg.rafeeq.app.ui.EdgeClearance.FAB_END_RESERVE_DP.dp)"),
        )
    }
}
