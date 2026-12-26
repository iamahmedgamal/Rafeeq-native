package eg.rafeeq.app.transit

import eg.rafeeq.app.transit.ui.TransitGrid
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The transit section grid's column count, tested as the rule rather than as its spelling.
 *
 * The assertion this replaces lived in `MushafReaderColorsTest` and read the composable's source text for
 * `chunked(4)`. It went red the day Muse changed the rule, which is the only thing it ever caught, and it said
 * nothing about why four was right or when two is. These cases state the reasoning: the count follows the narrower
 * of the tile width and the font scale, at the boundaries either side of each.
 *
 * The two numbers it turns on, and where they come from:
 *  - 83.5dp is the narrowest four-column tile that still holds a 16-character label at 13sp in two lines:
 *    67.5dp of text plus 16dp of the tile's own padding.
 *  - 1.2 is the first tenth of a scale step above 1.17, the scale at which two lines stop fitting that tile
 *    (57.5dp of text per line against 67.5dp available).
 */
class TransitGridColumnsTest {

    private val content390 = 358f // 390 minus the scaffold's 16 on each side
    private val content320 = 288f // 320 minus the same

    @Test fun theNumbersThemselves() {
        assertEquals(83.5f, TransitGrid.MIN_TILE_DP, 0f)
        assertEquals(1.2f, TransitGrid.TWO_COLUMN_SCALE, 0f)
        assertEquals(8f, TransitGrid.FOUR_COLUMN_GAP_DP, 0f)
        assertEquals(12f, TransitGrid.TWO_COLUMN_GAP_DP, 0f)
    }

    /** A 390 screen at the default scale draws four: its tile is exactly the minimum, and "exactly" is enough. */
    @Test fun a390ScreenAtOneDrawsFour() {
        assertEquals(4, TransitGrid.columns(content390, 1f))
    }

    /** One dp narrower and the four-column tile is under the minimum, so the grid drops to two. */
    @Test fun justUnderTheTileMinimumDrawsTwo() {
        assertEquals(4, TransitGrid.columns(358f, 1f))
        assertEquals(2, TransitGrid.columns(357f, 1f))
    }

    /** A 320 screen at the default scale: a four-column tile would be 66dp, so two. */
    @Test fun a320ScreenAtOneDrawsTwo() {
        assertEquals(2, TransitGrid.columns(content320, 1f))
    }

    /** A wider phone keeps four, because the tile grows with the screen rather than the count. */
    @Test fun a430ScreenAtOneDrawsFour() {
        assertEquals(4, TransitGrid.columns(430f - 32f, 1f))
    }

    /** The font-scale switch, either side of 1.2, on a screen that would otherwise draw four. */
    @Test fun theScaleSwitchIsAtOnePointTwo() {
        assertEquals(4, TransitGrid.columns(content390, 1.19f))
        assertEquals(2, TransitGrid.columns(content390, 1.2f))
        assertEquals(2, TransitGrid.columns(content390, 2f))
    }

    /** Either constraint alone is enough: a wide screen at a large scale still drops to two. */
    @Test fun theNarrowerConstraintWins() {
        assertEquals(2, TransitGrid.columns(430f - 32f, 2f))
        assertEquals(2, TransitGrid.columns(content320, 1.5f))
    }
}
