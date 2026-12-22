package eg.rafeeq.app.transit.ui

import eg.rafeeq.app.transit.liveseats.LiveFreshness
import eg.rafeeq.app.transit.liveseats.LiveSeatsResult
import eg.rafeeq.app.transit.liveseats.LiveTrip
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class LiveSeatsCardsTest {
    @Test fun oldCountsCannotPromiseOrDenySeats() {
        val stale = eg.rafeeq.app.transit.liveseats.LiveFreshness.STALE
        assertEquals(seatsLineAr(trip(null)), boardSeatsLine(trip(0), stale))
        assertEquals(seatsLineAr(trip(null)), boardSeatsLine(trip(9), stale))
    }

    @Test fun freshZeroStillMeansSoldOut() {
        assertEquals("نفدت المقاعد", boardSeatsLine(trip(0), eg.rafeeq.app.transit.liveseats.LiveFreshness.LIVE))
    }

    private fun board(freshness: LiveFreshness, fetchedAt: Instant) = LiveSeatsResult(
        operator = "enr", freshness = freshness, trips = listOf(trip(9)),
        fetchedAt = fetchedAt, bookingUrl = null,
    )

    @Test fun liveBoardLeftOpenPastItsWindowDropsTheCount() {
        val fetchedAt = Instant.parse("2026-12-18T10:00:00Z")
        val live = board(LiveFreshness.LIVE, fetchedAt)
        // Inside the 15-minute window: count shows, no age label.
        val inside = fetchedAt.plusSeconds(14 * 60)
        assertEquals(LiveFreshness.LIVE, live.effectiveFreshness(inside))
        assertEquals("آخر مقاعد · 9", boardChipLabel(trip(9), live, inside))
        assertNull(live.staleLabelAr(inside))
        // Left open past the window: the same read is stale, the chip
        // count is gone, and the age label says so above the trips.
        val aged = fetchedAt.plusSeconds(16 * 60)
        assertEquals(LiveFreshness.STALE, live.effectiveFreshness(aged))
        assertNull(boardChipLabel(trip(9), live, aged))
        assertNull(boardChipLabel(trip(0), live, aged))
        // Live and zero: «نفدت» prints (22 Dec) - only an aged or unknown count hides.
        assertEquals("نفدت", boardChipLabel(trip(0), live, inside))
        assertEquals(
            "آخر تحديث من 16 دقيقة · راجع المحطة — المقاعد تتأكد وقت الحجز",
            live.staleLabelAr(aged),
        )
    }

    @Test fun staleAgeReadsInHoursAndDaysNotThousandsOfMinutes() {
        val now = Instant.parse("2026-12-18T10:00:00Z")
        assertEquals(
            "آخر تحديث من 3 ساعة · راجع المحطة — المقاعد تتأكد وقت الحجز",
            board(LiveFreshness.STALE, now.minusSeconds(3 * 3600)).staleLabelAr(now),
        )
        assertEquals(
            "آخر تحديث من 2 يوم · راجع المحطة — المقاعد تتأكد وقت الحجز",
            board(LiveFreshness.STALE, now.minusSeconds(2 * 24 * 3600)).staleLabelAr(now),
        )
        assertNull(boardChipLabel(trip(49), board(LiveFreshness.STALE, now.minusSeconds(3600)), now))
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
        assertEquals("راجع المحطة — المقاعد تتأكد وقت الحجز", seatsLineAr(trip(null)))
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
