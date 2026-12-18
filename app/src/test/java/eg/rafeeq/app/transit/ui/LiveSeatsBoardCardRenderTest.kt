package eg.rafeeq.app.transit.ui

import eg.rafeeq.app.transit.liveseats.LiveTrip
import org.junit.Assert.assertEquals
import org.junit.Test

/** Card-level rendering lines for a known route trip, not engine data. */
class LiveSeatsBoardCardRenderTest {
    @Test fun knownRouteTripRendersSeatsLine() {
        val trip = LiveTrip(
            id = "1", operator = "enr", fromName = "القاهرة", toName = "الإسكندرية",
            departAt = "2026-12-13T08:00:00", seatsLeft = 42,
        )
        assertEquals("متبقي 42 مقعد", seatsLineAr(trip))
        assertEquals("8:00 ص", departClockAr(trip.departAt))
    }
}
