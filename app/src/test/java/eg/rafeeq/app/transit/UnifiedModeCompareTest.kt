package eg.rafeeq.app.transit

import eg.rafeeq.app.transit.bus.BusOperatorIds
import eg.rafeeq.app.transit.bus.BusTrip
import eg.rafeeq.app.transit.unified.DepartureOrigin
import eg.rafeeq.app.transit.unified.UnifiedBooking
import eg.rafeeq.app.transit.unified.UnifiedDeparture
import eg.rafeeq.app.transit.unified.UnifiedMode
import eg.rafeeq.app.transit.unified.UnifiedModeCompare
import eg.rafeeq.app.transit.unified.UnifiedSeats
import eg.rafeeq.app.transit.unified.UnifiedTripPayload
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class UnifiedModeCompareTest {
    private fun row(mode: UnifiedMode, minutes: Int?, fare: Double?) = UnifiedDeparture(
        "x", BusOperatorIds.GOBUS, "x", mode, "A", "B", null, null, minutes, fare, false, UnifiedSeats.Unknown,
        UnifiedBooking("https://example.test", UnifiedBooking.Kind.CHECK_OFFICIAL), DepartureOrigin.TIMETABLE,
        UnifiedTripPayload.Coach(BusTrip(id = "x", operator = BusOperatorIds.GOBUS, fromName = "A", toName = "B", bookable = true), "1", "2"),
        null, null,
    )

    @Test fun oneModeAloneIsNotAComparison() {
        assertTrue(UnifiedModeCompare.of(emptyList()).isEmpty())
        assertTrue(UnifiedModeCompare.of(listOf(row(UnifiedMode.BUS, 80, 15.0))).isEmpty())
    }

    @Test fun eachModeReportsItsCheapestAndFastestAndUnknownStaysUnknown() {
        val lines = UnifiedModeCompare.of(listOf(
            row(UnifiedMode.BUS, 200, 90.0), row(UnifiedMode.BUS, 180, 120.0), row(UnifiedMode.TRAIN, null, null),
        ))
        val bus = lines.single { it.mode == UnifiedMode.BUS }
        assertEquals(90.0, bus.fromFare!!, 0.0)
        assertEquals(180, bus.shortestMinutes)
        val train = lines.single { it.mode == UnifiedMode.TRAIN }
        assertNull(train.fromFare)
        assertNull(train.shortestMinutes)
    }
}
