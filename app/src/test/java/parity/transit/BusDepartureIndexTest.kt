package parity.transit

import eg.rafeeq.app.transit.bus.BusDepartureHour
import eg.rafeeq.app.transit.bus.BusTrip
import eg.rafeeq.app.transit.bus.busDepartureHours
import eg.rafeeq.app.transit.bus.busTimelessCount
import eg.rafeeq.app.transit.bus.busTripsInHour
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The board's departure index, for the 2026-12-20 data where one route carries up to 25 trips.
 *
 * The screen has to say how many there are and let a finger reach one hour without scrolling past every card.
 */
class BusDepartureIndexTest {

    private fun trip(id: String, departAt: String?) = BusTrip(id = id, operator = "gobus", departAt = departAt)

    @Test
    fun hoursAreListedInDepartureOrderWithTheirCounts() {
        val trips = listOf(
            trip("a", "2026-12-20T15:30:00"),
            trip("b", "2026-12-20T09:00:00"),
            trip("c", "2026-12-20T15:45:00"),
            trip("d", "2026-12-20T09:20:00"),
            trip("e", "2026-12-20T15:00:00"),
        )
        assertEquals(listOf(BusDepartureHour(9, 2), BusDepartureHour(15, 3)), busDepartureHours(trips))
    }

    @Test
    fun oneRouteWithTwentyFiveTripsStaysOneEntryPerHour() {
        val trips = (0 until 25).map { trip("t$it", "2026-12-20T%02d:%02d:00".format(8 + it / 5, (it % 5) * 10)) }
        val hours = busDepartureHours(trips)
        assertEquals(5, hours.size)
        assertEquals(25, hours.sumOf { it.count })
    }

    @Test
    fun anHourHoldsOnlyItsOwnTrips() {
        val trips = listOf(trip("a", "2026-12-20T09:00:00"), trip("b", "2026-12-20T10:00:00"), trip("c", "2026-12-20T09:59:00"))
        assertEquals(listOf("a", "c"), busTripsInHour(trips, 9).map { it.id })
    }

    @Test
    fun rowsWithNoTimeAreCountedApartAndNeverGivenAnHour() {
        val trips = listOf(trip("a", "2026-12-20T09:00:00"), trip("snap", null), trip("bad", "—"))
        assertEquals(listOf(BusDepartureHour(9, 1)), busDepartureHours(trips))
        assertEquals(2, busTimelessCount(trips))
        assertEquals(emptyList<BusTrip>(), busTripsInHour(trips, 9).filter { it.departAt == null })
    }
}
