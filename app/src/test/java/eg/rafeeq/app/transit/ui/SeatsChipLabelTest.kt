package eg.rafeeq.app.transit.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * Seat chip beside the price: count at 10+, last seats under 10, «نفدت» at a live 0, hidden when null.
 *
 * The zero case flipped on 22 Dec with the live-seats rule: a zero is now read at the moment of the search, so it
 * is evidence and prints instead of hiding (Ahmed via main, 22 Dec).
 */
class SeatsChipLabelTest {
    @Test fun boundaries() {
        assertNull(seatsChipLabel(null))
        assertEquals("نفدت", seatsChipLabel(0))
        // Zero seats with standing left is still a train you can board.
        assertEquals("وقوف متاح · 12", seatsChipLabel(0, 12))
        // Muse, 20 Dec (trains shell item 9): the last-seats label drops the word «مقعد» - «آخر مقاعد · 9».
        assertEquals("آخر مقاعد · 1", seatsChipLabel(1))
        assertEquals("آخر مقاعد · 9", seatsChipLabel(9))
        assertEquals("متبقي 10 مقعد", seatsChipLabel(10))
        assertEquals("متبقي 49 مقعد", seatsChipLabel(49))
    }
}
