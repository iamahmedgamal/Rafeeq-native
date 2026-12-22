package eg.rafeeq.app.transit.bus

import eg.rafeeq.app.transit.MiniJson
import eg.rafeeq.trains.BusAvailability
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM tests for the GoBus / High Jet normalizers (ports of
 * server/_liveBus.js). Fixture values are synthetic except where the
 * shape itself was verified live (field names, the SeatNo-0 driver
 * row, the date trap).
 */
class BusNormalizersTest {

    private val goBusTripsJson = """
        [
          {"TripData_Id":1234567,"TripSubData_Id":89,"TripDateTime":"2026-12-11T08:30:00","TimeMinutes":345,
           "TripServKind_NameA":"Super Go","TripOfficeFrom_NameA":"عبد المنعم رياض","TripOfficeTo_NameA":"محرم بك",
           "TripPrice":400,"TripPrice_GoCome":750,"RemainChairs":12,"TotalChairs":49,"CanRes":1},
          {"TripData_Id":1234568,"TripSubData_Id":90,"TripDateTime":"2026-12-12T08:30:00","TimeMinutes":345,
           "TripServKind_NameA":"Super Go","TripOfficeFrom_NameA":"عبد المنعم رياض","TripOfficeTo_NameA":"محرم بك",
           "TripPrice":400,"RemainChairs":5,"TotalChairs":49,"CanRes":1},
          {"TripData_Id":1234569,"TripSubData_Id":91,"TripDateTime":"2026-12-11T10:00:00","TimeMinutes":0,
           "TripServKind_NameA":"","TripServKind_NameE":"Elite","TripOfficeFrom_NameA":"","TripOfficeFrom_NameE":"Tahrir",
           "TripOfficeTo_NameA":"Moharram Bek","TripPrice":0,"RemainChairs":0,"TotalChairs":49,"CanRes":0}
        ]
    """.trimIndent()

    @Test fun goBusTrips_dateTrapAndFields() {
        val trips = BusNormalizers.normalizeGoBusTrips(MiniJson.parse(goBusTripsJson), "2026-12-11")
        // The 2026-12-12 row is dropped: a date the API does not understand returns other days' trips.
        assertEquals(2, trips.size)
        val first = trips[0]
        assertEquals("gobus:1234567:89", first.id)
        assertEquals("2026-12-11T08:30:00", first.departAt)
        assertEquals("2026-12-11T14:15:00", first.arriveAt)
        assertEquals(345, first.durationMin)
        assertEquals("Super Go", first.className)
        assertEquals(400.0, first.fareEgp)
        assertEquals(750.0, first.fareRoundTripEgp)
        assertEquals(12, first.seatsLeft)
        assertEquals(49, first.seatsTotal)
        assertTrue(first.bookable)
        assertEquals(1234567L, first.tripDataId)
        // Price 0 is no fare at all; 0 remaining seats is really sold out; empty Arabic falls back to English.
        val second = trips[1]
        assertEquals("Elite", second.className)
        assertNull(second.fareEgp)
        assertNull(second.arriveAt)
        assertEquals(BusAvailability.SoldOut, second.availability())
        assertTrue(!second.bookable)
    }

    @Test fun goBusTrips_badDateYieldsNothing() {
        assertTrue(BusNormalizers.normalizeGoBusTrips(MiniJson.parse(goBusTripsJson), "11/12/2026").isEmpty())
        assertTrue(BusNormalizers.normalizeGoBusTrips("not json", "2026-12-11").isEmpty())
    }

    @Test fun goBusSeats_driverRowSkippedAndFreeCountExact() {
        // 50 rows: SeatNo 0 (driver) + seats 1..49 — 12 free, 36 booked, 1 unknown.
        val rows = StringBuilder("[")
        rows.append("""{"SeatNo":0,"row":0,"col":0,"Status":0,"ResID":0,"SeatPrice":400},""")
        for (no in 1..49) {
            val (status, res) = when {
                no <= 12 -> 0 to 0
                no == 13 -> 5 to 0 // unknown: status neither 0 nor booked
                else -> 2 to 1000 + no
            }
            rows.append("""{"SeatNo":$no,"row":${(no - 1) / 4 + 1},"col":${(no - 1) % 4},"Status":$status,"ResID":$res,"SeatPrice":400},""")
        }
        rows.setLength(rows.length - 1)
        rows.append("]")
        val map = BusNormalizers.normalizeGoBusSeats(MiniJson.parse(rows.toString()))
        assertEquals(49, map?.total) // the driver row never counts
        assertEquals(12, map?.free)
        assertEquals(36, map?.taken)
        assertEquals(1, map?.unknown)
        assertEquals(12, map?.seats?.count { it.state == BusSeatState.FREE })
        // Status 5 with no reservation is a status this build has no evidence for: shown, not selectable, not free.
        assertEquals(1, map?.seats?.count { it.state == BusSeatState.UNKNOWN && !it.selectable })
    }

    @Test fun goBusSeats_emptyIsFailureNotEmptyBus() {
        assertNull(BusNormalizers.normalizeGoBusSeats(MiniJson.parse("[]")))
        assertNull(BusNormalizers.normalizeGoBusSeats(MiniJson.parse("null")))
    }

    private val goBusPlacesJson = """
        [{"TripRegion_NameA":"القاهرة","Stations":[
          {"Code":8,"NameA":"عبد المنعم رياض","IsShowFromWeb_Cust_From":true,"IsShowFromWeb_Cust_To":true},
          {"Code":9,"NameA":"مدينة نصر","IsShowFromWeb_Cust_From":true,"IsShowFromWeb_Cust_To":false},
          {"Code":"ABC","NameA":"Bad"}]},
         {"TripRegion_NameA":"الإسكندرية","Stations":[
          {"Code":18,"NameA":"محرم بك","IsShowFromWeb_Cust_From":false,"IsShowFromWeb_Cust_To":true}]}]
    """.trimIndent()

    @Test fun goBusPlaces_flagsKeptSeparate() {
        val places = BusNormalizers.normalizeGoBusPlaces(MiniJson.parse(goBusPlacesJson))
        assertEquals(3, places.size) // the "ABC" code is dropped, never queried
        val tahrir = places.first { it.id == "8" }
        assertTrue(tahrir.sells && tahrir.sellsFrom && tahrir.sellsTo)
        val nasr = places.first { it.id == "9" }
        assertTrue(nasr.sellsFrom && !nasr.sellsTo)
        val beek = places.first { it.id == "18" }
        assertTrue(!beek.sellsFrom && beek.sellsTo)
        assertEquals("الإسكندرية", beek.region)
    }

    private val highJetTripsJson = """
        {"data":[
          {"id":615,"route_id":7,"trip_date":"2026-12-11","departure_time":"08:00:00","arrival_time":"13:30:00",
           "boarding_stop_name":"Cairo","alighting_stop_name":"Hurghada","route_name":"Cairo-Hurghada",
           "base_price":500,"two_way_price":950,"available_seats":45,"status":"scheduled"},
          {"id":616,"route_id":7,"trip_date":"2026-12-11","departure_time":"22:00:00","arrival_time":"03:30:00",
           "boarding_stop_name":"Cairo","alighting_stop_name":"Hurghada",
           "base_price":500,"available_seats":0,"status":"scheduled"},
          {"id":617,"route_id":7,"trip_date":"2026-12-10","departure_time":"08:00:00","arrival_time":"13:30:00","status":"scheduled"},
          {"id":618,"route_id":7,"trip_date":"2026-12-11","departure_time":"bad","arrival_time":"13:30:00","status":"scheduled"}
        ]}
    """.trimIndent()

    @Test fun highJetTrips_nextDayArrivalAndNoClassName() {
        val trips = BusNormalizers.normalizeHighJetTrips(MiniJson.parse(highJetTripsJson), "2026-12-11")
        assertEquals(2, trips.size) // wrong day + bad time are dropped
        val first = trips[0]
        assertEquals("highjet:615", first.id)
        assertEquals("2026-12-11T08:00:00", first.departAt)
        assertEquals("2026-12-11T13:30:00", first.arriveAt)
        assertEquals(330, first.durationMin)
        assertNull(first.className) // the operator publishes no class name — never guessed
        assertEquals(500.0, first.fareEgp)
        assertEquals(950.0, first.fareRoundTripEgp)
        assertEquals(45, first.seatsLeft)
        assertTrue(first.bookable)
        // An arrival earlier than the departure is the next morning, not a negative trip.
        val second = trips[1]
        assertEquals("2026-12-12T03:30:00", second.arriveAt)
        assertEquals(330, second.durationMin)
        assertEquals(BusAvailability.SoldOut, second.availability())
    }

    private val highJetNetworkJson = """
        {"data":[
          {"id":7,"name":"Cairo - Hurghada","stops":[
            {"stop_name":"Cairo","sequence_order":2,"can_board":true,"can_alight":false},
            {"stop_name":"Hurghada","sequence_order":1,"can_board":false,"can_alight":true}]}]}
    """.trimIndent()
    private val highJetStopsJson = """
        {"data":[
          {"stop_id":101,"stop_name":"Cairo"},
          {"stop_id":102,"stop_name":"Hurghada"},
          {"stop_id":"x","stop_name":"Bad"}]}
    """.trimIndent()

    @Test fun highJetNetwork_routeOrderKept() {
        val (places, routes) = BusNormalizers.normalizeHighJetNetwork(
            MiniJson.parse(highJetNetworkJson), MiniJson.parse(highJetStopsJson),
        )
        assertEquals(2, places.size)
        assertEquals(1, routes.size)
        // Stops keep the operator's published order (sequence_order), not the JSON order.
        assertEquals("Hurghada", routes[0].stops[0].name)
        assertTrue(routes[0].stops[0].canAlight)
        assertEquals("Cairo", routes[0].stops[1].name)
        assertTrue(routes[0].stops[1].canBoard)
    }
}
