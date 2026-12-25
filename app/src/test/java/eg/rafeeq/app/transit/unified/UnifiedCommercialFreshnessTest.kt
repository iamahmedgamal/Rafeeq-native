package eg.rafeeq.app.transit.unified

import eg.rafeeq.app.transit.bus.BusOperatorIds
import eg.rafeeq.app.transit.bus.BusTrip
import org.junit.Assert.*
import org.junit.Test
import java.time.Instant

class UnifiedCommercialFreshnessTest {
    @Test fun oldOrUnknownReadKeepsScheduleButNotAvailabilityOrFare() {
        val time = Instant.parse("2026-12-25T09:00:00Z")
        val bus = BusTrip(id = "fixture", operator = BusOperatorIds.GOBUS, fromName = "A", toName = "B", bookable = true)
        val row = UnifiedDeparture(
            "fixture", BusOperatorIds.GOBUS, "fixture", UnifiedMode.BUS, "A", "B",
            null, null, 80, 15.0, false, UnifiedSeats.Count(7),
            UnifiedBooking("https://example.test", UnifiedBooking.Kind.BOOK),
            DepartureOrigin.LIVE, UnifiedTripPayload.Coach(bus, "1", "2"), time, "https://example.test",
        )
        assertEquals(row, UnifiedCommercialFreshness.forDisplay(row, time.plusSeconds(119)))
        val old = UnifiedCommercialFreshness.forDisplay(row, time.plusSeconds(120))
        assertEquals(80, old.durationMinutes)
        assertNull(old.fareEgp)
        assertEquals(UnifiedSeats.Unknown, old.seats)
        assertEquals(UnifiedBooking.Kind.CHECK_OFFICIAL, old.booking.kind)
        assertNull(UnifiedCommercialFreshness.forDisplay(row.copy(readAt = null), time).fareEgp)
        assertFalse(UnifiedCommercialFreshness.isCurrent(row, time.minusSeconds(1)))
        assertTrue(UnifiedCommercialFreshness.isConfirmedAvailable(row, time.plusSeconds(119)))
        assertFalse(UnifiedCommercialFreshness.isConfirmedAvailable(row, time.plusSeconds(120)))
        assertFalse(UnifiedCommercialFreshness.isConfirmedAvailable(row.copy(readAt = null), time))
        assertFalse(UnifiedCommercialFreshness.isConfirmedAvailable(row.copy(origin = DepartureOrigin.TIMETABLE), time))
        // A source that answered "available" without a count is NOT confirmed available (review, 25 Dec): the
        // rule is shared with the live bus board through SeatAvailabilityRule, and a missing count is unknown
        // there. This line used to assert the opposite and was the inconsistency itself.
        assertFalse(UnifiedCommercialFreshness.isConfirmedAvailable(row.copy(seats = UnifiedSeats.AvailableWithoutCount), time))
        for (seats in listOf(UnifiedSeats.Count(0), UnifiedSeats.Count(-1), UnifiedSeats.SoldOut, UnifiedSeats.CounterZero, UnifiedSeats.Unknown)) {
            assertFalse(UnifiedCommercialFreshness.isConfirmedAvailable(row.copy(seats = seats), time))
        }
    }
}
