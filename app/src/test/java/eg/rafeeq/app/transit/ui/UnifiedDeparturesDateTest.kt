package eg.rafeeq.app.transit.ui

import java.time.LocalDate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedDeparturesDateTest {
    @Test fun onlySelectedTravelDayIsAccepted() {
        val day = LocalDate.of(2026, 12, 21)
        assertTrue(departureMatchesDay("2026-12-21T08:00:00", day))
        assertFalse(departureMatchesDay("2026-12-20T08:00:00", day))
        assertFalse(departureMatchesDay("2026-12-22T08:00:00", day))
        assertFalse(departureMatchesDay("08:00", day))
        assertFalse(departureMatchesDay(null, day))
    }
}
