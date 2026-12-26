package eg.rafeeq.app.transit.bus

import org.junit.Assert.*
import org.junit.Test

class BusVideoDisplayTest {
    @Test fun hourLabelsAreUnambiguousAndHandleMidnight() {
        assertEquals("\u206610:00–10:59\u2069", BusDepartureIndex.hourLabel(10))
        assertEquals("\u206600:00–00:59\u2069", BusDepartureIndex.hourLabel(0))
        assertEquals("\u206623:00–23:59\u2069", BusDepartureIndex.hourLabel(23))
    }
    @Test fun invalidOrHiddenHourSelectionResets() {
        val hours = listOf(BusDepartureHour(10, 1), BusDepartureHour(13, 2))
        assertEquals(10, BusDepartureIndex.visibleHour(10, hours))
        assertNull(BusDepartureIndex.visibleHour(20, hours))
        assertNull(BusDepartureIndex.visibleHour(10, hours.take(1)))
        assertNull(BusDepartureIndex.visibleHour(10, emptyList()))
    }
    @Test fun publishedLatinClassNamePreservesOrderAndArabicIsUnchanged() {
        assertEquals("\u20665 stars\u2069", BusDepartureIndex.isolateLatinLabel("5 stars"))
        assertEquals("\u2066Royal Stars\u2069", BusDepartureIndex.isolateLatinLabel("Royal Stars"))
        assertEquals("مكيف", BusDepartureIndex.isolateLatinLabel("مكيف"))
        assertEquals("VIP مكيف", BusDepartureIndex.isolateLatinLabel("VIP مكيف"))
    }
}
