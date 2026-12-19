package eg.rafeeq.app.transit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The line ids live in one list now; these tests keep the maps that key off them from drifting apart.
 * A line in LINE_LABEL but not in LINE_COLOR draws with no colour, a line in PACE but nowhere else is
 * scheduled and never named, and neither would fail a build on its own.
 */
class MetroLinesTest {

    @Test fun everyMapCoversExactlyTheLineIds() {
        val ids = MetroLines.IDS.toSet()
        assertEquals("LINE_LABEL", ids, MetroPresentation.LINE_LABEL.keys)
        assertEquals("LINE_COLOR", ids, MetroPresentation.LINE_COLOR.keys)
        assertEquals("PACE", ids, MetroLines.PACE.keys)
    }

    @Test fun everyLineHasSomethingToDrawAndSomethingToSay() {
        for (id in MetroLines.IDS) {
            assertTrue("$id has no label", (MetroPresentation.LINE_LABEL[id] ?: "").isNotBlank())
            val color = MetroPresentation.LINE_COLOR.getValue(id)
            assertEquals("$id is not opaque", 0xFF, (color ushr 24) and 0xFF)
            assertTrue("$id has no pace", MetroLines.PACE.getValue(id) > 0.0)
        }
    }

    /** The solver schedules with this table; the values are the ones it shipped with, not new guesses. */
    @Test fun thePaceTableKeepsTheShippedValues() {
        assertEquals(2.32, MetroLines.PACE.getValue("line1"), 0.0)
        assertEquals(2.0, MetroLines.PACE.getValue("line2"), 0.0)
        assertEquals(2.15, MetroLines.PACE.getValue("line3"), 0.0)
        assertEquals(2.2, MetroLines.PACE.getValue("line4"), 0.0)
    }
}
