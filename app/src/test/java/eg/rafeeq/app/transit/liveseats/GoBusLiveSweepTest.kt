package eg.rafeeq.app.transit.liveseats

import eg.rafeeq.app.transit.bus.BusOperatorIds
import eg.rafeeq.app.transit.bus.BusPlace
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * GoBus on the live-seat contract after the 2026-12-15 fix: the picker keeps its cities, the source expands
 * a city to the company's own stations and asks every pair, and the answer keeps the operator's own hour,
 * fare, class and seat count.
 *
 * The row shapes here are the operator's real ones (read 2026-12-15): TripDateTime, TripPrice, RemainChairs,
 * TotalChairs, TripServKind_NameA, TripData_Id, TripSubData_Id.
 */
class GoBusLiveSweepTest {

    private val day = LocalDate.parse("2026-12-15")

    private fun station(id: String, name: String, region: String, from: Boolean = true, to: Boolean = true) =
        BusPlace(
            id = id, name = name, region = region, operator = BusOperatorIds.GOBUS,
            sells = from || to, sellsFrom = from, sellsTo = to,
        )

    private val catalogue = listOf(
        station("615", "هايبر وان", "القاهرة", from = false, to = false),
        station("8", "عبد المنعم رياض", "القاهرة"),
        station("15", "الجيزة", "القاهرة"),
        station("64", "سيدي جابر _ سموحة", "الاسكندرية"),
        station("18", "محرم بك", "الاسكندرية"),
    )

    private fun row(
        tripDataId: Int,
        tripSubDataId: Int,
        time: String,
        seats: Int,
        total: Int,
        price: Int,
        klass: String = "GoMini",
    ): Map<String, Any> = mapOf(
        "TripData_Id" to tripDataId.toDouble(),
        "TripSubData_Id" to tripSubDataId.toDouble(),
        "TripDateTime" to "2026-12-15T$time:00",
        "TripPrice" to price.toDouble(),
        "RemainChairs" to seats.toDouble(),
        "TotalChairs" to total.toDouble(),
        "TripServKind_NameA" to klass,
        "TripOfficeFrom_NameA" to "عبد المنعم رياض ( التحرير ) ",
    )

    @Test
    fun cityResolvesToTheCompanysStationsInsideIt() {
        assertEquals(
            listOf("8", "15"),
            GoBusStationPairs.stationsFor(catalogue, "القاهرة", departing = true).map { it.id },
        )
        // «الإسكندرية» and the operator's «الاسكندرية» are the same city under the picker's own normalisation.
        assertEquals(
            listOf("64", "18"),
            GoBusStationPairs.stationsFor(catalogue, "الإسكندرية", departing = false).map { it.id },
        )
    }

    @Test
    fun stationCodeAndStationNameBothResolveToOneStation() {
        assertEquals(listOf("8"), GoBusStationPairs.stationsFor(catalogue, "8", departing = true).map { it.id })
        assertEquals(
            listOf("8"),
            GoBusStationPairs.stationsFor(catalogue, "عبد المنعم رياض", departing = true).map { it.id },
        )
    }

    @Test
    fun aRealAnswerKeepsItsHourFareClassAndCount() {
        val trips = GoBusLiveNormalizers.parseTrips(
            listOf(row(3497474, 22194390, "23:00", seats = 10, total = 13, price = 390)),
            "عبد المنعم رياض",
            "سيدي جابر",
            LocalDate.of(2026, 12, 15),
        )
        assertEquals(1, trips.size)
        val trip = trips.first()
        assertEquals("2026-12-15T23:00:00", trip.departAt)
        assertEquals(390.0, trip.fareEgp!!, 0.001)
        assertEquals("GoMini", trip.className)
        assertEquals(10, trip.seatsLeft)
        assertEquals(13, trip.seatsTotal)
        assertEquals("عبد المنعم رياض", trip.fromName)
    }

    @Test
    fun theSameBusFromTwoStationsIsOneRowAtItsEarliestDeparture() {
        val trips = GoBusLiveNormalizers.mergeSameBus(
            listOf(
                LiveTrip(id = "gobus:3497474:22194390:2026-12-15T23:00:00", operator = "gobus", departAt = "2026-12-15T23:00:00", fromName = "عبد المنعم رياض", toName = "سيدي جابر", seatsLeft = 10),
                LiveTrip(id = "gobus:3497474:22194471:2026-12-15T23:00:00", operator = "gobus", departAt = "2026-12-15T23:00:00", fromName = "ميامي", toName = "سيدي جابر", seatsLeft = 6),
                LiveTrip(id = "gobus:3502595:22206207:2026-12-15T21:30:00", operator = "gobus", departAt = "2026-12-15T21:30:00", fromName = "عبد المنعم رياض", toName = "محرم بك", seatsLeft = 4),
                LiveTrip(id = "gobus:3502595:22206203:2026-12-15T20:00:00", operator = "gobus", departAt = "2026-12-15T20:00:00", fromName = "التجمع الخامس", toName = "محرم بك", seatsLeft = 4),
            )
        )
        assertEquals(listOf("gobus:3502595:22206203:2026-12-15T20:00:00", "gobus:3497474:22194390:2026-12-15T23:00:00"), trips.map { it.id })
    }

    @Test
    fun aCitySweepAsksEveryStationPairAndReturnsTheRealTrips() = runBlocking {
        val asked = ArrayList<String>()
        val answers = mapOf(
            "8|64" to listOf(row(3497474, 22194390, "23:00", 10, 13, 390)),
            "8|18" to listOf(row(3502595, 22206207, "21:30", 4, 13, 390)),
            "15|64" to emptyList<Map<String, Any>>(),
            "15|18" to emptyList<Map<String, Any>>(),
        )
        val source = GoBusLiveSeatsSource(
            getJson = { url ->
                val from = url.substringAfter("From=").substringBefore("&")
                val to = url.substringAfter("To=").substringBefore("&")
                asked += "$from|$to"
                answers["$from|$to"]
            },
            fromName = { "القاهرة" },
            toName = { "الإسكندرية" },
            stations = { catalogue },
            pause = {},
            paceMs = 0,
        )
        val trips = source.fetch("القاهرة", "الإسكندرية", day)!!

        assertEquals(listOf("8|64", "8|18", "15|64", "15|18"), asked)
        assertEquals(2, trips.size)
        val late = trips.first { it.departAt == "2026-12-15T23:00:00" }
        assertEquals(10, late.seatsLeft)
        assertEquals(13, late.seatsTotal)
        assertEquals(390.0, late.fareEgp!!, 0.001)
        // The station the bus actually leaves from, not the city the rider picked.
        assertEquals("عبد المنعم رياض", late.fromName)
        assertEquals("سيدي جابر _ سموحة", late.toName)
    }

    @Test
    fun aSweepWhereEveryPairFailedIsAFailureNotAnEmptyBoard() = runBlocking {
        val source = GoBusLiveSeatsSource(
            getJson = { null },
            stations = { catalogue },
            pause = {},
            paceMs = 0,
        )
        assertNull(source.fetch("القاهرة", "الإسكندرية", day))
    }

    @Test
    fun aSweepThatAnsweredWithNoTripsIsAnEmptyBoard() = runBlocking {
        val source = GoBusLiveSeatsSource(
            getJson = { emptyList<Map<String, Any>>() },
            stations = { catalogue },
            pause = {},
            paceMs = 0,
        )
        assertTrue(source.fetch("القاهرة", "الإسكندرية", day)!!.isEmpty())
    }
}
