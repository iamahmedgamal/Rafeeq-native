package eg.rafeeq.app.transit.bus

import eg.rafeeq.app.transit.MiniJson
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The GoBus seat map against real answers, captured live on 22 Dec and kept in `app/src/test/resources/gobus/`.
 *
 * The three files are chosen for what they prove rather than for looking normal: an ordinary 56-seat coach where the
 * operator's own count agrees with the grid, the trip that carries `Status 1` and a `Status 3` seat that already
 * holds a reservation, and a 13-seat minibus whose count does not agree with the grid and which carries a status
 * this build has no evidence for.
 */
class GoBusSeatMapTest {

    private fun payload(name: String): Any? {
        val text = javaClass.classLoader!!.getResourceAsStream("gobus/$name")!!
            .bufferedReader().readText()
        return MiniJson.parse(text)
    }

    private fun map(name: String): BusSeatMap {
        val counts = BusNormalizers.normalizeGoBusSeats(payload(name))!!
        return BusSeatMap(
            seats = counts.seats, total = counts.total, free = counts.free, taken = counts.taken,
            offline = counts.offline, unknown = counts.unknown, readAtMillis = 0L, sourceUrl = "",
        )
    }

    @Test fun missingReservationNeverMakesASeatFreeAndDuplicatesInvalidateCount() {
        // The real entry point parses provider JSON; MiniJson represents all numeric fields as Double.
        // Kotlin literal Int fixtures fail the normalizer's strict number contract before reaching the tested guard.
        val raw = """{"SeatNo":1,"Status":0,"PosX":0,"PosY":0}"""
        val parsed = BusNormalizers.normalizeGoBusSeats(MiniJson.parse("[$raw]"))!!
        assertEquals(BusSeatState.UNKNOWN, parsed.seats.single().state)
        assertFalse(parsed.seats.single().selectable)
        assertNull(BusNormalizers.normalizeGoBusSeats(MiniJson.parse("[$raw,$raw]")))
    }

    @Test fun incompleteCoordinatesAndDuplicatePositionsNeverDrawASeatAtOrigin() {
        val ordinary = map("seats-3436757-21804201.json")
        val seats = ordinary.seats
        assertFalse(ordinary.copy(seats = seats.mapIndexed { i, seat -> if (i == 0) seat.copy(posX = null) else seat }).drawable)
        assertFalse(ordinary.copy(seats = seats.mapIndexed { i, seat -> if (i == 0) seat.copy(posX = seats[1].posX, posY = seats[1].posY) else seat }).drawable)
        val mini = map("seats-minibus-14.json")
        assertEquals(13, mini.total)
        assertEquals(56, ordinary.total)
        assertFalse(mini.seats.map { it.posX to it.posY } == ordinary.seats.map { it.posX to it.posY })
        assertTrue(ordinary.copy(readAtMillis = 1000).isCurrent(120999))
        assertFalse(ordinary.copy(readAtMillis = 1000).isCurrent(121000))
        assertFalse(ordinary.copy(readAtMillis = 1000).isCurrent(999))
    }

    @Test fun anOrdinaryCoachSplitsIntoTheFourStates() {
        val map = map("seats-3436757-21804201.json")
        // 57 rows in the answer, 56 seats: SeatNo 0 is the front of the bus, not a seat for sale.
        assertEquals(56, map.total)
        assertEquals(36, map.free)
        assertEquals(16, map.offline)
        assertEquals(4, map.taken)
        assertEquals(0, map.unknown)
        // The operator's RemainChairs on this trip is 52, and free + offline is 52: the number may be printed.
        assertEquals(52, map.available)
        assertEquals(52, honestSeatCount(52, map))
        // Any other count is not printed at all - the screen never works out a number of its own.
        assertNull(honestSeatCount(51, map))
        assertNull(honestSeatCount(null, map))
    }

    @Test fun aStatusThreeSeatWithNoReservationIsFreeButNotOnline() {
        val map = map("seats-3436757-21804201.json")
        val first = map.seats.first { it.no == 1 }
        assertEquals(BusSeatState.OFFLINE, first.state)
        assertFalse(first.selectable)
        assertEquals(350.0, first.priceEgp!!, 0.001)
        // ...and it still carries the operator's drawing coordinates, which is what the sheet draws from.
        assertEquals(60, first.posX)
        assertEquals(40, first.posY)
    }

    @Test fun aReservationIdDecidesTheStateWhateverTheStatusSays() {
        val map = map("seats-3470543-21978407.json")
        // This trip is the reason the state is read from ResID: two seats carry Status 1 and two carry Status 3,
        // and all four hold a reservation id, so all four are taken. Counting only Status 2 as taken would have
        // reported four seats as free that are sold.
        val statusOne = map.seats.filter { it.status == 1 }
        assertEquals(2, statusOne.size)
        assertTrue(statusOne.all { it.state == BusSeatState.TAKEN })
        assertTrue(map.seats.filter { it.status == 3 }.all { it.state == BusSeatState.TAKEN })
        assertEquals(35, map.taken)
        assertEquals(26, map.free)
        assertEquals(0, map.offline)
        // Here the operator's own count happens to match free + offline, so the number is printed.
        assertEquals(26, honestSeatCount(26, map))
    }

    @Test fun aCountThatDisagreesWithTheGridPrintsNoNumber() {
        // 13-seat minibus: the operator says 14 free and the grid holds 11, so the sheet shows no number at all
        // rather than a number it worked out itself (main, 22 Dec).
        val map = map("seats-minibus-14.json")
        assertEquals(13, map.total)
        assertEquals(11, map.free)
        assertEquals(11, map.available)
        assertNull(honestSeatCount(14, map))
        // A status this build has no evidence for is neither free nor selectable, and it is not counted.
        val unknown = map.seats.filter { it.state == BusSeatState.UNKNOWN }
        assertEquals(1, unknown.size)
        assertFalse(unknown.first().selectable)
        assertEquals(1, map.unknown)
    }

    @Test fun theMapIsDrawnFromTheOperatorsOwnCoordinates() {
        val map = map("seats-3436757-21804201.json")
        assertTrue(map.drawable)
        assertEquals(60, map.minX)
        assertEquals(300, map.maxX)
        assertEquals(40, map.minY)
        assertEquals(620, map.maxY)
        // The aisle is a gap in the coordinates, not a column someone decided on: no seat sits at x=180.
        assertTrue(map.seats.none { it.posX == 180 })
    }
}
