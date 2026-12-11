package eg.rafeeq.app.transit.ui

import eg.rafeeq.app.transit.liveseats.LiveTrip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LiveSeatsCardsTest {

    private fun trip(seats: Int?) = LiveTrip(
        id = "t1", operator = "enr", fromName = "القاهرة", toName = "الإسكندرية",
        seatsLeft = seats,
    )

    @Test fun soldOutIsZeroOnly() {
        assertEquals("نفدت المقاعد", seatsLineAr(trip(0)))
    }

    @Test fun missingCountIsUncertainNeverSoldOut() {
        assertEquals("المقاعد غير مؤكدة — اتأكد وقت الحجز", seatsLineAr(trip(null)))
    }

    @Test fun knownCountWesternDigits() {
        assertEquals("متبقي 49 مقعد", seatsLineAr(trip(49)))
    }

    @Test fun departClockParsedOrNull() {
        assertEquals("12:00", departClockAr("2026-12-12T12:00:00"))
        assertNull(departClockAr(null))
        assertNull(departClockAr("2026-12-12"))
        assertNull(departClockAr("garbage"))
    }
}
