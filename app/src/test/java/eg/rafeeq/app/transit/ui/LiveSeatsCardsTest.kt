package eg.rafeeq.app.transit.ui

import eg.rafeeq.app.transit.liveseats.LiveTrip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class LiveSeatsCardsTest {
    @Test fun oldCountsCannotPromiseOrDenySeats() {
        val stale = eg.rafeeq.app.transit.liveseats.LiveFreshness.STALE
        assertEquals(seatsLineAr(trip(null)), boardSeatsLine(trip(0), stale))
        assertEquals(seatsLineAr(trip(null)), boardSeatsLine(trip(9), stale))
    }

    @Test fun freshZeroStillMeansSoldOut() {
        assertEquals("نفدت المقاعد", boardSeatsLine(trip(0), eg.rafeeq.app.transit.liveseats.LiveFreshness.LIVE))
    }

    @Test fun rejectsInfiniteFare() {
        assertNull(eg.rafeeq.app.transit.liveseats.lsFare("1e999"))
    }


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
        // 12-hour, no leading zero, app meridiem — never raw 24h.
        assertEquals("12:00 ظهرًا", departClockAr("2026-12-12T12:00:00"))
        assertEquals("8:00 ص", departClockAr("2026-12-12T08:00:00"))
        assertEquals("7:45 م", departClockAr("2026-12-12T19:45:00"))
        assertEquals("12:30 ص", departClockAr("2026-12-12T00:30:00"))
        assertNull(departClockAr(null))
        assertNull(departClockAr("2026-12-12"))
        assertNull(departClockAr("garbage"))
        assertNull(departClockAr("2026-12-12T25:00:00"))
    }

    @Test fun overnightArrivalIsMarkedNextDay() {
        assertEquals(
            "1:30 ص (اليوم التالي)",
            tripClockAr("2026-12-14T01:30:00", referenceIso = "2026-12-13T23:00:00"),
        )
        assertEquals(
            "11:30 م",
            tripClockAr("2026-12-13T23:30:00", referenceIso = "2026-12-13T20:00:00"),
        )
    }
}
