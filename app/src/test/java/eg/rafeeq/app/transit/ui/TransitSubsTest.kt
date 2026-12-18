package eg.rafeeq.app.transit.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class TransitSubsTest {
    @Test fun chipsFollowAhmedOrderWithoutBestOrDuplicateMicrobus() {
        // Ahmed, 2026-12-15: «الأفضل» removed for good (it was the metro under
        // another name); main sections in their stable order with stands last,
        // then BRT / capital train / monorail below them.
        assertEquals(
            listOf("metro", "trains", "intercity", "buses", "stands"),
            TRANSIT_MAIN_SUBS.map { it.first }
        )
        assertEquals(
            listOf("brt", "lrt", "monorail"),
            TRANSIT_SECONDARY_SUBS.map { it.first }
        )
        assertEquals(TRANSIT_MAIN_SUBS + TRANSIT_SECONDARY_SUBS, TRANSIT_SUBS)
        assertFalse("«الأفضل» must not come back", TRANSIT_SUBS.any { it.first == "best" || it.second == "الأفضل" })
        assertEquals(TRANSIT_SUBS.size, TRANSIT_SUBS.map { it.second }.distinct().size)
    }
}
