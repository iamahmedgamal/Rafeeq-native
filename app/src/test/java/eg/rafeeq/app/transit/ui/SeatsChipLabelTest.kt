package eg.rafeeq.app.transit.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Seat chip beside the price: count at 10+, last seats under 10, none at 0, hidden when null. */
class SeatsChipLabelTest {
    @Test fun boundaries() {
        assertNull(seatsChipLabel(null))
        assertEquals("مفيش مقاعد", seatsChipLabel(0))
        assertEquals("آخر مقاعد · 1 مقعد", seatsChipLabel(1))
        assertEquals("آخر مقاعد · 9 مقعد", seatsChipLabel(9))
        assertEquals("متبقي 10 مقعد", seatsChipLabel(10))
        assertEquals("متبقي 49 مقعد", seatsChipLabel(49))
    }
}
