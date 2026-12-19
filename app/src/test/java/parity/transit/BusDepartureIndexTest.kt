package parity.transit

import eg.rafeeq.app.transit.bus.BusDepartureHour
import eg.rafeeq.app.transit.bus.BusDepartureIndex
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The bus board's departure index, for the 2026-12-20 data where one route carries up to 25 trips.
 *
 * The board has to say how many trips there are and let a finger reach one hour without scrolling past every
 * card; a row with no readable time is counted apart rather than given an invented hour.
 */
class BusDepartureIndexTest {

    @Test
    fun hoursAreListedInDepartureOrderWithTheirCounts() {
        val at = listOf("2026-12-20T15:30:00", "2026-12-20T09:00:00", "2026-12-20T15:45:00", "2026-12-20T09:20:00", "2026-12-20T15:00:00")
        assertEquals(listOf(BusDepartureHour(9, 2), BusDepartureHour(15, 3)), BusDepartureIndex.hours(at))
    }

    @Test
    fun oneRouteWithTwentyFiveTripsStaysOneEntryPerHour() {
        val at = (0 until 25).map { "2026-12-20T%02d:%02d:00".format(8 + it / 5, (it % 5) * 10) }
        val hours = BusDepartureIndex.hours(at)
        assertEquals(5, hours.size)
        assertEquals(25, hours.sumOf { it.count })
    }

    @Test
    fun anHourHoldsOnlyItsOwnTrips() {
        val at = listOf("2026-12-20T09:00:00", "2026-12-20T10:00:00", "2026-12-20T09:59:00")
        assertEquals(listOf(0, 2), BusDepartureIndex.positionsInHour(at, 9))
    }

    @Test
    fun rowsWithNoTimeAreCountedApartAndNeverGivenAnHour() {
        val at = listOf("2026-12-20T09:00:00", null, "—")
        assertEquals(listOf(BusDepartureHour(9, 1)), BusDepartureIndex.hours(at))
        assertEquals(2, BusDepartureIndex.timeless(at))
        assertEquals(emptyList<Int>(), BusDepartureIndex.positionsInHour(at, 9).filter { at[it] == null })
    }
}
