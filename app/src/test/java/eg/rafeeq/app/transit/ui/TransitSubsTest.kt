package eg.rafeeq.app.transit.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class TransitSubsTest {
    @Test fun chipsFollowAhmedOrderWithoutDuplicateMicrobus() {
        assertEquals(
            listOf("best", "metro", "trains", "intercity", "buses", "stands", "brt", "lrt", "monorail"),
            TRANSIT_SUBS.map { it.first }
        )
        assertEquals(TRANSIT_SUBS.size, TRANSIT_SUBS.map { it.second }.distinct().size)
    }
}
