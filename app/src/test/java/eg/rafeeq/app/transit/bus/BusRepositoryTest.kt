package eg.rafeeq.app.transit.bus

import eg.rafeeq.app.transit.JMap
import eg.rafeeq.app.transit.TransportPriceSource
import eg.rafeeq.app.transit.TransportPrices
import eg.rafeeq.trains.BusAvailability
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * Repository behaviour with a fake HTTP layer + a fake snapshot
 * source. No network is touched. The fake answers are keyed by URL
 * substring ("getTrips", "connections", "getSeats").
 */
class BusRepositoryTest {

    private class FakeBusHttp(private val answers: Map<String, BusHttpResponse?>) : BusHttp {
        override suspend fun get(url: String): BusHttpResponse? {
            for ((key, resp) in answers) if (url.contains(key)) return resp
            return null
        }
    }

    private class FakePriceSource(
        private val origins: List<TransportPrices.Origin>,
        private val rowsByFile: Map<String, List<JMap>>,
    ) : TransportPriceSource {
        override fun index(): TransportPrices.Index =
            TransportPrices.Index("2026-12-02", "2026-11-30", emptyList(), origins)
        override fun rows(mode: String, file: String): List<JMap> =
            rowsByFile[file] ?: throw IllegalStateException("no chunk $file")
    }

    private fun goBusPlace(id: String, name: String) =
        BusPlace(id, name, null, BusOperatorIds.GOBUS, sells = true, sellsFrom = true, sellsTo = true)

    /** A place on the company's own API: the board only asks for `sj-station:<code>` ids. */
    private fun superJetStation(code: String, name: String) =
        BusPlace("sj-station:$code", name, null, BusOperatorIds.SUPERJET, sells = true, sellsFrom = true, sellsTo = true)

    private val superJetOwnBody = """
        {"status":true,"message":"","data":[
          {"id":9001,"tripTime":"2026-12-11T03:30","degree":"Five Stars","price":425,
           "available_seats":41,"fromStation":"الجيزة","toStation":"جرجا"}]}
    """.trimIndent()

    private fun distribusionPlace(id: String, name: String, operator: String) =
        BusPlace(id, name, null, operator, sells = true, sellsFrom = true, sellsTo = true, cityCode = id)

    private val goBusTripsBody = """
        [{"TripData_Id":1234567,"TripSubData_Id":89,"TripDateTime":"2026-12-11T08:30:00","TimeMinutes":345,
          "TripServKind_NameA":"Super Go","TripOfficeFrom_NameA":"عبد المنعم رياض","TripOfficeTo_NameA":"محرم بك",
          "TripPrice":400,"RemainChairs":12,"TotalChairs":49,"CanRes":1}]
    """.trimIndent()

    private val seatsBody = """
        [{"SeatNo":0,"row":0,"col":0,"Status":0,"ResID":0},
         {"SeatNo":1,"row":1,"col":0,"Status":0,"ResID":0},
         {"SeatNo":2,"row":1,"col":1,"Status":2,"ResID":77}]
    """.trimIndent()

    private val distribusionBody = """
        {"data":[
          {"id":"SUJT-EGCAIKAO-EGHRGHUN-2026-12-11T00:40-2026-12-11T06:25","type":"connections",
           "attributes":{"duration":20700,"departure_time":"2026-12-11T00:40","arrival_time":"2026-12-11T06:25",
            "cheapest_total_adult_price":48552,"cheapest_fare_class_code":"FARE-1","booked_out":false,"total_seats_left":null},
           "relationships":{"departure_station":{"data":{"id":"EGCAIKAO","type":"stations"}},
                            "arrival_station":{"data":{"id":"EGHRGHUN","type":"stations"}}}}
        ],
        "included":[
          {"id":"EGCAIKAO","type":"stations","attributes":{"code":"EGCAIKAO","name":"Cairo Mourad"}},
          {"id":"EGHRGHUN","type":"stations","attributes":{"code":"EGHRGHUN","name":"Hurghada El-Nasr"}},
          {"id":"SUJT-FARE-1","type":"fare_classes","attributes":{"code":"FARE-1","name":"5 stars"}}
        ]}
    """.trimIndent()

    private val snapshotRow: JMap = linkedMapOf(
        "id" to "gobus-36-1-Super Go D-2026-12-02",
        "operator" to "Go Bus",
        "origin" to "Assiut ElMoalemin",
        "destination" to "Hurghada",
        "originAr" to "اسيوط المعلمين",
        "destinationAr" to "الغردقة",
        "serviceClass" to "Super Go D",
        "durationMinutes" to 300.0,
        "priceTravelDate" to "2026-12-02",
        "priceFetchedAt" to "2026-11-30",
        "startFrom" to 400.0,
    )

    /** The same row as the 2026-12-20 set: it publishes a departure time, so the trip must carry it. */
    private val snapshotRowWithTime: JMap = linkedMapOf(
        "id" to "gobus-36-1-Super Go D-2026-12-20T07:15",
        "operator" to "Go Bus",
        "origin" to "Assiut ElMoalemin",
        "destination" to "Hurghada",
        "originAr" to "اسيوط المعلمين",
        "destinationAr" to "الغردقة",
        "serviceClass" to "Super Go D",
        "durationMinutes" to 300.0,
        "priceTravelDate" to "2026-12-20",
        "priceFetchedAt" to "2026-12-19",
        "startFrom" to 400.0,
        "earliestDeparture" to "07:15",
    )

    private fun snapshotSource(rows: List<JMap> = listOf(snapshotRow)) = FakePriceSource(
        origins = listOf(TransportPrices.Origin("اسيوط المعلمين", "bus-04.json", 15, listOf("الغردقة"))),
        rowsByFile = mapOf("bus-04.json" to rows),
    )

    @Test fun board_snapshotRowWithAPublishedTimeCarriesIt() = runBlocking {
        val repo = DefaultBusRepository(BusApi(FakeBusHttp(emptyMap())), snapshotSource(listOf(snapshotRowWithTime)))
        val state = repo.board(
            "gobus",
            goBusPlace("36", "اسيوط المعلمين"),
            goBusPlace("1", "الغردقة"),
            LocalDate.parse("2026-12-20"),
        )
        assertTrue(state is BusBoardState.Snapshot)
        val trip = (state as BusBoardState.Snapshot).trips.single()
        // The row's own time on the row's own travel date - the shape the card prints.
        assertEquals("2026-12-20T07:15", trip.departAt)
        assertEquals("07:15", trip.departHhMm())
    }

    @Test fun board_liveGoBus() = runBlocking {
        val repo = DefaultBusRepository(BusApi(FakeBusHttp(mapOf("getTrips" to BusHttpResponse(200, goBusTripsBody)))), null)
        val state = repo.board("gobus", goBusPlace("8", "عبد المنعم رياض"), goBusPlace("18", "محرم بك"), LocalDate.parse("2026-12-11"))
        assertTrue(state is BusBoardState.Live)
        val live = state as BusBoardState.Live
        assertEquals(1, live.trips.size)
        assertEquals(12, live.trips[0].seatsLeft)
        assertEquals(BusAvailability.Available(12), live.trips[0].availability())
    }

    @Test fun board_emptyLiveIsNotAnError() = runBlocking {
        val repo = DefaultBusRepository(
            BusApi(FakeBusHttp(mapOf("connections" to BusHttpResponse(200, """{"data":[],"included":[]}""")))),
            null,
        )
        val state = repo.board(
            "bluebus",
            distribusionPlace("EGCAI", "القاهرة", "bluebus"),
            distribusionPlace("EGALE", "الإسكندرية", "bluebus"),
            LocalDate.parse("2026-12-11"),
        )
        assertTrue(state is BusBoardState.Live)
        assertTrue((state as BusBoardState.Live).trips.isEmpty()) // genuinely no service, not an error
    }

    @Test fun board_superJetOwnApiIsLive() = runBlocking {
        // The SuperJet board reads the company's own API since patch 03 of the 25 Dec pack (it carries real
        // station ids and available_seats); Distribusion is no longer the source for this operator.
        val repo = DefaultBusRepository(
            BusApi(FakeBusHttp(mapOf("search-trips" to BusHttpResponse(200, superJetOwnBody))), clock = { 0L }),
            null,
        )
        val state = repo.board(
            "superjet",
            superJetStation("6", "الجيزة"),
            superJetStation("129", "جرجا"),
            LocalDate.parse("2026-12-11"),
        )
        assertTrue(state is BusBoardState.Live)
        val trip = (state as BusBoardState.Live).trips.single()
        assertEquals(425.0, trip.fareEgp!!, 0.001)
        assertEquals(BusAvailability.Available(41), trip.availability())
    }

    @Test fun board_gatedGoesToHandoff() = runBlocking {
        // A 403 from the company's own API is a block: the board hands off to the operator's site and never
        // prints a number it does not have.
        val repo = DefaultBusRepository(
            BusApi(FakeBusHttp(mapOf("search-trips" to BusHttpResponse(403, ""))), clock = { 0L }),
            null,
        )
        val state = repo.board(
            "superjet",
            superJetStation("6", "الجيزة"),
            superJetStation("129", "جرجا"),
            LocalDate.parse("2026-12-11"),
        )
        assertTrue(state is BusBoardState.Handoff)
        assertEquals("superjet", (state as BusBoardState.Handoff).descriptor.id)
    }

    @Test fun board_failureFallsBackToSnapshot() = runBlocking {
        val repo = DefaultBusRepository(BusApi(FakeBusHttp(emptyMap())), snapshotSource())
        val state = repo.board(
            "gobus",
            goBusPlace("36", "اسيوط المعلمين"),
            goBusPlace("1", "الغردقة"),
            LocalDate.parse("2026-12-11"),
        )
        assertTrue(state is BusBoardState.Snapshot)
        val snap = state as BusBoardState.Snapshot
        assertEquals("2026-12-02", snap.travelDate)
        assertEquals("2026-11-30", snap.fetchedAt)
        val trip = snap.trips.single()
        assertEquals(400.0, trip.fareEgp)
        assertEquals(null, trip.departAt) // this fixture row publishes no time, so the card says "not stated"
        assertEquals(BusAvailability.Uncertain("no seat count in the answer"), trip.availability())
        assertTrue(trip.priceNoteAr?.contains("400") == true)
    }

    @Test fun board_failureWithoutSnapshotIsUnavailable() = runBlocking {
        val repo = DefaultBusRepository(BusApi(FakeBusHttp(emptyMap())), snapshotSource())
        val state = repo.board(
            "gobus",
            goBusPlace("8", "عبد المنعم رياض"),
            goBusPlace("18", "محرم بك"),
            LocalDate.parse("2026-12-11"),
        )
        assertTrue(state is BusBoardState.Unavailable)
        assertTrue((state as BusBoardState.Unavailable).bookUrl.contains("go-bus.com"))
    }

    @Test fun board_handoffOperatorNeverHitsNetwork() = runBlocking {
        val repo = DefaultBusRepository(BusApi(FakeBusHttp(emptyMap())), null)
        val state = repo.board(
            "whitebus",
            goBusPlace("1", "x"),
            goBusPlace("2", "y"),
            LocalDate.parse("2026-12-11"),
        )
        assertTrue(state is BusBoardState.Handoff)
        assertEquals("whitebus", (state as BusBoardState.Handoff).descriptor.id)
    }

    @Test fun seatMap_goBusOnly() = runBlocking {
        val repo = DefaultBusRepository(BusApi(FakeBusHttp(mapOf("getSeats" to BusHttpResponse(200, seatsBody)))), null)
        val trip = BusTrip(
            id = "gobus:1234567:89", operator = "gobus",
            tripDataId = 1234567L, tripSubDataId = 89L,
            departAt = "2026-12-11T08:30:00",
            fromName = "عبد المنعم رياض", toName = "محرم بك", bookable = true,
        )
        val ok = repo.seatMap(trip)
        assertTrue(ok is BusSeatMapResult.Ok)
        val map = (ok as BusSeatMapResult.Ok).map
        assertEquals(2, map.total)
        assertEquals(1, map.free)
        assertEquals(1, map.taken)
        // A non-GoBus trip has no seat map: BadRequest, never a fabricated map.
        val highJet = trip.copy(id = "highjet:615", operator = "highjet", tripDataId = null, tripSubDataId = null)
        val refused = repo.seatMap(highJet)
        assertTrue(refused is BusSeatMapResult.Failed)
        assertEquals(BusError.BadRequest, (refused as BusSeatMapResult.Failed).error)
    }
}
