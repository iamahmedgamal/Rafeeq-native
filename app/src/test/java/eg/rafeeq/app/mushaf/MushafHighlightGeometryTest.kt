package eg.rafeeq.app.mushaf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The arithmetic the page-highlight layer draws with (Claude's review, item 6).
 *
 * A box drawn a few pixels off a verse is worse than no box: it points at the wrong words and looks certain. These
 * are the numbers, not a screenshot - the frame that proves the whole layer is a separate check.
 */
class MushafHighlightGeometryTest {

    // A layout box that is taller than the sheet's own ratio, which is the real reader: the page is fitted by width
    // and centred vertically.
    private val layoutWidth = 1000
    private val layoutHeight = 2000
    private val bitmapWidth = AYAHINFO_IMAGE_WIDTH
    private val bitmapHeight = AYAHINFO_IMAGE_HEIGHT

    private fun near(expected: Float, actual: Float) =
        assertEquals(expected.toDouble(), actual.toDouble(), 0.01)

    @Test
    fun theSheetIsFittedByItsNarrowerAxisAndCentred() {
        val p = pagePlacement(layoutWidth, layoutHeight, bitmapWidth, bitmapHeight)!!
        near(1000f / 1280f, p.scale)
        near(0f, p.left)
        near((2000f - 2071f * (1000f / 1280f)) / 2f, p.top)
    }

    @Test
    fun aBoxLandsOnItsOwnPixelsAtOneToOneZoom() {
        val p = pagePlacement(layoutWidth, layoutHeight, bitmapWidth, bitmapHeight)!!
        val box = MushafAyahinfo.AyahHighlight.LineBox(line = 3, left = 100f, right = 200f, top = 50f, bottom = 100f)
        val r = highlightRectOnScreen(box, p, layoutWidth, layoutHeight, zoom = 1f, panX = 0f, panY = 0f)!!
        near(78.125f, r.left)
        near(156.25f, r.right)
        near(230.078125f, r.top)
        near(269.140625f, r.bottom)
    }

    @Test
    fun zoomMovesTheBoxAboutTheCentreAndThenByThePan() {
        val p = pagePlacement(layoutWidth, layoutHeight, bitmapWidth, bitmapHeight)!!
        val box = MushafAyahinfo.AyahHighlight.LineBox(line = 3, left = 100f, right = 200f, top = 50f, bottom = 100f)
        val r = highlightRectOnScreen(box, p, layoutWidth, layoutHeight, zoom = 2f, panX = 10f, panY = -20f)!!
        // centre 500,1000; fitted 78.125 / 230.078125 -> 500 + (fitted - 500) * 2 + pan
        near(-333.75f, r.left)
        near(-559.84375f, r.top)
        // The box keeps its own size, doubled.
        near((156.25f - 78.125f) * 2f, r.width)
        near((269.140625f - 230.078125f) * 2f, r.height)
    }

    @Test
    fun aBoxWithNoVerticalExtentDrawsNothing() {
        val p = pagePlacement(layoutWidth, layoutHeight, bitmapWidth, bitmapHeight)!!
        val flat = MushafAyahinfo.AyahHighlight.LineBox(line = 3, left = 100f, right = 200f)
        assertNull(
            "a line box without top/bottom must not become a rectangle somewhere on the page",
            highlightRectOnScreen(flat, p, layoutWidth, layoutHeight, 1f, 0f, 0f),
        )
    }

    @Test
    fun aTrimmedPageIsNotTheCoordinateSpace() {
        assertTrue(highlightSpaceMatches(AYAHINFO_IMAGE_WIDTH, AYAHINFO_IMAGE_HEIGHT))
        assertFalse("page 1 is trimmed to its ink and must not carry boxes", highlightSpaceMatches(1280, 1200))
        assertFalse(highlightSpaceMatches(0, 0))
    }
    @Test
    fun croppedSheetOffsetsAndClipsHighlightToInk() {
        val box = MushafAyahinfo.AyahHighlight.LineBox(3, 100f, 200f, 50f, 100f)
        val cropped = cropAyahinfoLineBox(box, 120, 30, 60, 40)!!
        near(0f, cropped.left)
        near(60f, cropped.right)
        near(20f, cropped.top)
        near(40f, cropped.bottom)
        assertNull(cropAyahinfoLineBox(box, 300, 0, 40, 100))
    }
}
