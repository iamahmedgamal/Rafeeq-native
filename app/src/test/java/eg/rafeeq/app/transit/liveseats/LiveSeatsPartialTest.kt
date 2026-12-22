package eg.rafeeq.app.transit.liveseats

import eg.rafeeq.app.transit.bus.BusOperatorIds
import eg.rafeeq.app.transit.bus.BusPlace
import eg.rafeeq.app.transit.bus.SuperJetCity
import eg.rafeeq.app.transit.bus.SuperJetStation
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The «partial» fact (review, 22 Dec): a sweep that could not ask every station pair, or that lost a pair while
 * the rest answered, used to return a board that looked whole. Cairo has 14 stations, the pair cap asks 20 of
 * them, and the departures that board at the stations nobody asked simply vanished — a route could read as «no
 * trips» while the bus was running. Ahmed's rule is the one encoded here: the data is complete, or it does not
 * look complete.
 *
 * The flag lives on [LiveTrip] so it survives the merge and the engine's cache, and [LiveSeatsResult.partial]
 * carries it up to the card, which prints it above the rows.
 */
class LiveSeatsPartialTest {

    // ── SuperJet ────────────────────────────────────────────────────────────────────────────────────────────

    private fun superJetCatalog(): List<SuperJetCity> = listOf(
        SuperJetCity(
            "19", "القاهرة",
            listOf(
                SuperJetStation("1", "المطار"),
                SuperJetStation("3", "رمسيس"),
                SuperJetStation("5", "عبدالمنعم رياض"),
                SuperJetStation("6", "الجيزة"),
                SuperJetStation("144", "نادي السكة"),
            ),
        ),
        SuperJetCity("20", "الاسكندرية", listOf(SuperJetStation("7", "محرم بك"))),
    )

    private fun superJetPayload(fromStationId: Double): Any = mapOf(
        "status" to true,
        "message" to "",
        "data" to listOf(
            mapOf(
                "id" to "201662",
                "degree_id" to 8.0,
                "from_station_id" to fromStationId,
                "to_station_id" to 7.0,
                "price" to 205.0,
                "round_price" to 410.0,
                "degree" to "Five stars",
                "fromCity" to "القاهرة",
                "toCity" to "الاسكندرية",
                "fromStation" to "رمسيس",
                "toStation" to "محرم بك",
                "bus_type" to "Five stars",
                "tripTime" to "2026-12-14 05:30:00",
                "tripDate" to "2026-12-14",
                "available_seats" to 41.0,
            )
        ),
    )

    @Test
    fun superJetSaysSoWhenThePairCapLeftStationsUnasked() = runBlocking {
        val cities = superJetCatalog()
        assertEquals("the whole route is five station pairs", 5, SuperJetStationPairs.allPairs(cities, "القاهرة", "الاسكندرية").size)
        assertEquals("the cap asks two of them", 2, SuperJetStationPairs.pairs(cities, "القاهرة", "الاسكندرية", maxPairs = 2).size)

        val source = SuperJetLiveSeatsSource(
            getJson = { url ->
                superJetPayload(url.substringAfter("station_from_id=").substringBefore("&").toDouble())
            },
            cities = { cities },
            pause = { },
            paceMs = 0,
            maxPairs = 2,
            today = { LocalDate.of(2026, 12, 12) },
        )
        val trips = source.fetch("القاهرة", "الاسكندرية", LocalDate.of(2026, 12, 14))!!
        assertEquals("the asked pairs still answer", 1, trips.size)
        assertTrue("a capped sweep is partial, every row of it", trips.all { it.partial })
    }

    @Test
    fun superJetSaysSoWhenOnePairOfTheSweepFailed() = runBlocking {
        val cities = superJetCatalog()
        val source = SuperJetLiveSeatsSource(
            getJson = { url ->
                if (url.contains("station_from_id=3&")) null
                else superJetPayload(url.substringAfter("station_from_id=").substringBefore("&").toDouble())
            },
            cities = { cities },
            pause = { },
            paceMs = 0,
            today = { LocalDate.of(2026, 12, 12) },
        )
        val trips = source.fetch("القاهرة", "الاسكندرية", LocalDate.of(2026, 12, 14))!!
        assertTrue("the four answered pairs still answer", trips.isNotEmpty())
        assertTrue("one dead pair makes the board partial", trips.all { it.partial })
    }

    @Test
    fun superJetSaysNothingWhenEveryPairAnswered() = runBlocking {
        val cities = superJetCatalog()
        val source = SuperJetLiveSeatsSource(
            getJson = { url ->
                superJetPayload(url.substringAfter("station_from_id=").substringBefore("&").toDouble())
            },
            cities = { cities },
            pause = { },
            paceMs = 0,
            today = { LocalDate.of(2026, 12, 12) },
        )
        val trips = source.fetch("القاهرة", "الاسكندرية", LocalDate.of(2026, 12, 14))!!
        assertTrue(trips.isNotEmpty())
        assertFalse("every pair asked and answered: the board is whole", trips.any { it.partial })
    }

    // ── GoBus ──────────────────────────────────────────────────────────────────────────────────────────────

    private fun goBusStation(id: String, name: String, region: String) = BusPlace(
        id = id, name = name, region = region, operator = BusOperatorIds.GOBUS,
        sells = true, sellsFrom = true, sellsTo = true,
    )

    private fun goBusCatalogue(): List<BusPlace> = listOf(
        goBusStation("8", "عبد المنعم رياض", "القاهرة"),
        goBusStation("15", "الجيزة", "القاهرة"),
        goBusStation("64", "سيدي جابر _ سموحة", "الاسكندرية"),
        goBusStation("18", "محرم بك", "الاسكندرية"),
    )

    private fun goBusRow(tripId: Int, subId: Int, time: String): Map<String, Any> = mapOf(
        "TripData_Id" to tripId.toDouble(),
        "TripSubData_Id" to subId.toDouble(),
        "TripDateTime" to "2026-12-15T$time:00",
        "TripPrice" to 390.0,
        "RemainChairs" to 10.0,
        "TotalChairs" to 13.0,
        "TripServKind_NameA" to "GoMini",
    )

    @Test
    fun goBusSaysSoWhenThePairCapLeftStationsUnasked() = runBlocking {
        val catalogue = goBusCatalogue()
        assertEquals("two Cairo stations x two Alexandria stations", 4, GoBusStationPairs.everyPair(catalogue, "القاهرة", "الإسكندرية").size)
        val source = GoBusLiveSeatsSource(
            getJson = { _ ->
                listOf(goBusRow(3497474, 22194390, "23:00"))
            },
            stations = { catalogue },
            pause = { },
            paceMs = 0,
            maxPairs = 2,
        )
        val trips = source.fetch("القاهرة", "الإسكندرية", LocalDate.of(2026, 12, 15))!!
        assertTrue(trips.isNotEmpty())
        assertTrue("two of four pairs asked is a partial board", trips.all { it.partial })
    }

    @Test
    fun goBusSaysSoWhenOnePairOfTheSweepFailed() = runBlocking {
        val source = GoBusLiveSeatsSource(
            getJson = { url ->
                if (url.contains("From=8&")) null
                else listOf(goBusRow(3497474, 22194390, "23:00"))
            },
            stations = { goBusCatalogue() },
            pause = { },
            paceMs = 0,
        )
        val trips = source.fetch("القاهرة", "الإسكندرية", LocalDate.of(2026, 12, 15))!!
        assertTrue(trips.isNotEmpty())
        assertTrue("a dead pair makes the board partial", trips.all { it.partial })
    }

    @Test
    fun goBusSaysNothingWhenEveryPairAnswered() = runBlocking {
        val source = GoBusLiveSeatsSource(
            getJson = { listOf(goBusRow(3497474, 22194390, "23:00")) },
            stations = { goBusCatalogue() },
            pause = { },
            paceMs = 0,
        )
        val trips = source.fetch("القاهرة", "الإسكندرية", LocalDate.of(2026, 12, 15))!!
        assertTrue(trips.isNotEmpty())
        assertFalse("every pair answered: the board is whole", trips.any { it.partial })
    }

    // ── the flag travels to the card ───────────────────────────────────────────────────────────────────────

    @Test
    fun theResultIsPartialWhenAnyRowIs() {
        val whole = LiveTrip(id = "a", operator = "x", fromName = "أ", toName = "ب", seatsLeft = 3)
        val cut = whole.copy(id = "b", partial = true)
        assertFalse(LiveSeatsResult("x", LiveFreshness.LIVE, listOf(whole), Instant.EPOCH, null).partial)
        assertTrue(LiveSeatsResult("x", LiveFreshness.LIVE, listOf(whole, cut), Instant.EPOCH, null).partial)
        assertFalse("an unavailable board carries no rows to call partial", LiveSeatsResult("x", LiveFreshness.UNAVAILABLE, emptyList(), Instant.EPOCH, null).partial)
    }

    @Test
    fun theEngineKeepsAPartialBoardPartialWhenItServesItFromItsCache() = runBlocking {
        var calls = 0
        val source = object : LiveSeatsSource {
            override val operator: String = "test-op"
            override val bookingUrl: String? = null
            override suspend fun fetch(fromId: String, toId: String, date: LocalDate): List<LiveTrip> {
                calls += 1
                return listOf(
                    LiveTrip(
                        id = "t1", operator = "test-op", fromName = "أ", toName = "ب",
                        seatsLeft = 3, partial = true,
                    )
                )
            }
        }
        val clock = Instant.parse("2026-12-22T10:00:00Z")
        val engine = LiveSeatsEngine(listOf(source), now = { clock })
        val day = LocalDate.of(2026, 12, 22)
        assertTrue("the first read is partial", engine.board("test-op", "1", "2", day).partial)
        assertTrue("a cached partial board stays partial", engine.board("test-op", "1", "2", day).partial)
        assertEquals("the second read came from the cache, not a second sweep", 1, calls)
    }
}
