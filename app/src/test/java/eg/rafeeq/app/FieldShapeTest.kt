package eg.rafeeq.app

import androidx.compose.foundation.shape.CornerSize
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.ui.theme.RafeeqRadius
import eg.rafeeq.app.ui.theme.rafeeqShapes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The shape a text field resolves to, read from the theme rather than from a screenshot (main, 22 Dec).
 *
 * Material3 draws an OutlinedTextField with `TextFieldTokens.ContainerShape`, which is `Shapes.extraSmall`. Until the
 * theme had a shapes slot that slot was Material's 4dp default, which is why 68 fields looked like they came from
 * another app. The field is a control inside a card, so it must land on the control radius - not 4, and not the chip
 * radius either.
 */
class FieldShapeTest {
    @Test fun theFieldLandsOnTheControlRadius() {
        assertEquals(CornerSize(RafeeqRadius.control), rafeeqShapes.extraSmall.topStart)
        assertEquals(13f, RafeeqRadius.control.value)
        assertTrue("a field must not be Material's 4dp default", rafeeqShapes.extraSmall.topStart != CornerSize(4.dp))
        assertTrue("a field must not be the chip radius", rafeeqShapes.extraSmall.topStart != CornerSize(RafeeqRadius.small))
    }

    @Test fun everySlotFollowsTheHierarchy() {
        // 24 modal/sheet, 18 main card, 16 row, 13 control, 8 chip - and the inner radius is always the smaller one.
        assertEquals(24f, RafeeqRadius.sheet.value)
        assertEquals(18f, RafeeqRadius.card.value)
        assertEquals(16f, RafeeqRadius.row.value)
        assertEquals(13f, RafeeqRadius.control.value)
        assertEquals(8f, RafeeqRadius.small.value)
        assertTrue("a card must be bigger than the control inside it", RafeeqRadius.card > RafeeqRadius.control)
        assertTrue("a row must be bigger than the control inside it", RafeeqRadius.row > RafeeqRadius.control)
        assertTrue("a sheet must be bigger than a card", RafeeqRadius.sheet > RafeeqRadius.card)
        assertEquals(CornerSize(RafeeqRadius.card), rafeeqShapes.medium.topStart)
        assertEquals(CornerSize(RafeeqRadius.sheet), rafeeqShapes.extraLarge.topStart)
    }
}
