package eg.rafeeq.app.transit.liveseats

import eg.rafeeq.app.transit.bus.BusOperatorIds
import eg.rafeeq.app.transit.bus.SuperJetCity
import eg.rafeeq.app.transit.bus.SuperJetStation
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * SuperJet live seats: the four rules measured on 2026-12-12, as tests. Every fixture below is a trimmed copy of
 * a real answer (القاهرة عبدالمنعم رياض 5 → الإسكندرية محرم بك 7, and القاهرة → الغردقة from three stations).
 */
class SuperJetLiveSeatsTest {

    private fun row(
        id: String,
        tripTime: String,
        seats: Double,
        price: Double = 205.0,
        fromStation: String = "عبدالمنعم رياض",
        fromStationId: Double = 5.0,
        toStation: String = "محرم بك",
        toStationId: Double = 7.0,
        degree: String = "Five stars",
        degreeId: Double = 8.0,
        busType: String = "Five stars",
    ): Map<String, Any?> = mapOf(
        "id" to id,
        "degree_id" to degreeId,
        "from_station_id" to fromStationId,
        "to_station_id" to toStationId,
        "price" to price,
        "round_price" to price * 2,
        "back_price" to price,
        "degree" to degree,
        "fromCity" to "القاهرة",
        "toCity" to "الإسكندرية",
        "fromStation" to fromStation,
        "toStation" to toStation,
        "bus_type" to busType,
        "timeInMinutes" to 60.0,
        "available_seats" to seats,
        "tripTime" to tripTime,
        // An empty hour is a real answer from the source, so the fixture has to be able to build one.
        "tripDate" to if (tripTime.length >= 10) tripTime.substring(0, 10) else "",
    )

    private fun payload(vararg rows: Map<String, Any?>): Any = mapOf(
        "status" to true,
        "message" to "",
        "data" to rows.toList(),
    )

    private fun catalog(): List<SuperJetCity> = listOf(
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
        SuperJetCity(
            "20", "الاسكندرية",
            listOf(SuperJetStation("7", "محرم بك")),
        ),
    )

    @Test
    fun parseRowsKeepsTheAskedDayAndDropsAnUnreadableHour() {
        val trips = SuperJetLiveNormalizers.parseRows(
            payload(
                row("197747", "2026-12-13 05:30:00", 27.0),
                row("197806", "2026-12-14 06:30:00", 49.0),   // another day: dropped
                row("197867", "", 39.0),                        // no hour: dropped, never invented
                row("", "2026-12-13 07:00:00", 12.0),           // no trip id: dropped
            ),
            date = "2026-12-13",
            fromCityName = "القاهرة",
            toCityName = "الاسكندرية",
        )
        assertEquals("one row of four is on the asked day and carries an hour", 1, trips.size)
        assertEquals("2026-12-13T05:30:00", trips[0].boarding[0].departAt)
        assertEquals(27, trips[0].seatsLeft)
        assertEquals("the operator's own class words are kept", "Five stars", trips[0].className)
        assertEquals("the fare is EGP as published", 205.0, trips[0].fareEgp!!, 0.001)
    }

    @Test
    fun rejectedStationAnswerIsNoRowsNotACrash() {
        val rejected = mapOf("status" to false, "message" to "المحطة غير موجودة", "data" to emptyList<Any>())
        val trips = SuperJetLiveNormalizers.parseRows(rejected, "2026-12-13", "القاهرة", "الاسكندرية")
        assertTrue("a rejected station answers no rows", trips.isEmpty())
    }

    @Test
    fun sameTripFromThreeStationsIsOneTripWithThreeBoardingStations() {
        val hurghada = listOf(
            row("201662", "2026-12-14 00:55:00", 41.0, 420.0, "عبدالمنعم رياض", 5.0, "الغردقة", 18.0),
            row("201662", "2026-12-14 00:40:00", 41.0, 420.0, "الجيزة", 6.0, "الغردقة", 18.0),
            row("201662", "2026-12-14 01:25:00", 41.0, 420.0, "نادي السكة", 144.0, "الغردقة", 18.0),
            row("201602", "2026-12-14 08:30:00", 47.0, 420.0, "عبدالمنعم رياض", 5.0, "الغردقة", 18.0),
        )
        val merged = SuperJetLiveNormalizers.mergeBoarding(
            hurghada.map {
                SuperJetLiveNormalizers.parseRows(payload(it), "2026-12-14", "القاهرة", "الغردقة").single()
            }
        )
        assertEquals("four answers are two buses", 2, merged.size)
        val first = merged[0]
        assertEquals("201662", first.tripId)
        assertEquals("the bus leaves its first stop, not the stop it was asked about", "2026-12-14T00:40:00", first.firstDepartAt)
        assertEquals("all three boarding stations are kept", 3, first.boarding.size)
        assertEquals(
            "boarding stations come in departure order",
            listOf("الجيزة", "عبدالمنعم رياض", "نادي السكة"),
            first.boarding.map { it.stationName },
        )
        assertEquals("the same bus keeps one seat count", 41, first.seatsLeft)
    }

    @Test
    fun missingBoardingCountNeverInheritsAnotherStationsInventory() {
        val first = row("201662", "2026-12-14 00:55:00", 41.0)
        val second = row("201662", "2026-12-14 00:40:00", 41.0, fromStation = "الجيزة", fromStationId = 6.0) - "available_seats"
        val merged = SuperJetLiveNormalizers.mergeBoarding(
            listOf(first, second).map { SuperJetLiveNormalizers.parseRows(payload(it), "2026-12-14", "القاهرة", "الإسكندرية").single() },
        ).single()
        assertNull(merged.seatsLeft)
    }

    @Test
    fun disagreeingSeatCountsAreUncertainInsteadOfANumber() {
        val rows = listOf(
            row("201662", "2026-12-14 00:55:00", 41.0, 420.0, "عبدالمنعم رياض", 5.0, "الغردقة", 18.0),
            row("201662", "2026-12-14 00:40:00", 39.0, 420.0, "الجيزة", 6.0, "الغردقة", 18.0),
        ).map { SuperJetLiveNormalizers.parseRows(payload(it), "2026-12-14", "القاهرة", "الغردقة").single() }
        val merged = SuperJetLiveNormalizers.mergeBoarding(rows)
        assertNull("two answers for one bus that disagree is not a count this app picks", merged[0].seatsLeft)
        assertEquals("uncertain, not sold out", SeatsState.UNCERTAIN, merged[0].toLiveTrip("القاهرة", "الغردقة").seatsState)
    }

    @Test
    fun zeroSeatsStaysSoldOutAndNoArrivalIsInvented() {
        val trip = SuperJetLiveNormalizers
            .parseRows(payload(row("197747", "2026-12-13 05:30:00", 0.0)), "2026-12-13", "القاهرة", "الاسكندرية")
            .single()
        val live = trip.toLiveTrip("القاهرة", "الاسكندرية")
        assertEquals(SeatsState.SOLD_OUT, live.seatsState)
        assertNull("the API publishes no arrival time, so none is computed", live.arriveAt)
        // LiveTrip has no duration field at all: the API publishes none, and timeInMinutes is not one.
        assertEquals(BusOperatorIds.SUPERJET, live.operator)
    }

    @Test
    fun indexRowIsTheHandoverShape() {
        val trip = SuperJetLiveNormalizers
            .parseRows(
                payload(row("201662", "2026-12-14 00:55:00", 41.0, 420.0, "عبدالمنعم رياض", 5.0, "الغردقة", 18.0)),
                "2026-12-14", "القاهرة", "الغردقة",
            )
            .single()
        val merged = SuperJetLiveNormalizers.mergeBoarding(listOf(trip)).single()
        val json = eg.rafeeq.app.transit.MiniJson.write(SuperJetLiveNormalizers.indexRow(merged, merged.boarding[0]))
        assertTrue("time is written with a space, the way the index stores it", json.contains("\"time\":\"2026-12-14 00:55:00\""))
        assertTrue("trip id is a number", json.contains("\"trip_id\":201662"))
        assertTrue("station ids are numbers", json.contains("\"from_station_id\":5"))
        assertTrue(json.contains("\"to_station_id\":18"))
        assertTrue(json.contains("\"operator\":\"superjet\""))
        assertTrue(json.contains("\"price_egp\":420"))
        assertTrue(json.contains("\"available_seats\":41"))
        assertTrue(json.contains("\"degree\":\"Five stars\""))
        assertTrue(json.contains("\"degree_id\":8"))
        assertEquals(
            "one index row per boarding station",
            merged.boarding.size,
            SuperJetLiveNormalizers.indexRows(listOf(merged)).size,
        )
    }

    @Test
    fun windowIsThirtyDaysWithTwoCacheLifetimes() {
        val today = LocalDate.of(2026, 12, 12)
        assertTrue("today is inside the window", SuperJetWindow.withinWindow(today, today))
        assertTrue("thirty days out is inside the window", SuperJetWindow.withinWindow(today.plusDays(30), today))
        assertTrue("ninety days out is outside it", !SuperJetWindow.withinWindow(today.plusDays(90), today))
        assertTrue("a past day is outside it", !SuperJetWindow.withinWindow(today.minusDays(1), today))
        assertEquals(SuperJetWindow.NEAR_WINDOW_MS, SuperJetWindow.windowMs(today, today))
        assertEquals(SuperJetWindow.NEAR_WINDOW_MS, SuperJetWindow.windowMs(today.plusDays(1), today))
        assertEquals(SuperJetWindow.FAR_WINDOW_MS, SuperJetWindow.windowMs(today.plusDays(2), today))
        assertEquals(10L * 60 * 1000, SuperJetWindow.NEAR_WINDOW_MS)
        assertEquals(60L * 60 * 1000, SuperJetWindow.FAR_WINDOW_MS)
    }

    @Test
    fun cityPairExpandsToStationPairsAndIsCapped() {
        val cities = catalog()
        val pairs = SuperJetStationPairs.pairs(cities, "القاهرة", "الاسكندرية")
        assertEquals("five Cairo stations x one Alexandria station", 5, pairs.size)
        assertTrue("every Cairo station is asked against the Alexandria one",
            pairs.any { it.first.id == "5" && it.second.id == "7" })
        val capped = SuperJetStationPairs.pairs(cities, "القاهرة", "الاسكندرية", maxPairs = 2)
        assertEquals(2, capped.size)
        assertEquals("a city id works as a picker value too", 5, SuperJetStationPairs.pairs(cities, "sj-city:19", "20").size)
        assertTrue("an unknown city is not a route", SuperJetStationPairs.pairs(cities, "القاهرة", "أسوان").isEmpty())
        assertTrue("the same city twice is not a route", SuperJetStationPairs.pairs(cities, "القاهرة", "القاهرة").isEmpty())
        // The cap spreads over both lists instead of eating the first origin stations (review, 22 Dec): with a cap
        // equal to the larger list, every origin and every destination is asked at least once.
        val wide = SuperJetStationPairs.pairs(cities, "القاهرة", "الاسكندرية", maxPairs = 4)
        assertEquals("the cap is respected", 4, wide.size)
        assertEquals("every origin station is asked at least once", 4, wide.map { it.first.id }.toSet().size)
        assertTrue("and the destination is still in every pair", wide.all { it.second.id == "7" })
    }

    @Test
    fun sourceAsksEveryStationPairWithAPauseAndMergesTheAnswers() = runBlocking {
        val calls = ArrayList<String>()
        val pauses = ArrayList<Long>()
        val source = SuperJetLiveSeatsSource(
            getJson = { url ->
                calls += url
                val from = url.substringAfter("station_from_id=").substringBefore("&")
                payload(row("201662", "2026-12-14 00:5${calls.size}:00", 41.0, 420.0, "عبدالمنعم رياض", from.toDouble(), "الغردقة", 18.0))
            },
            cities = { catalog() },
            fromCityName = { "القاهرة" },
            toCityName = { "الغردقة" },
            pause = { pauses += it },
            today = { LocalDate.of(2026, 12, 12) },
        )
        val trips = source.fetch("القاهرة", "الاسكندرية", LocalDate.of(2026, 12, 14))
        assertEquals("every station pair is asked", 5, calls.size)
        assertEquals("a pause between calls, never before the first", 4, pauses.size)
        assertTrue("the pause sits in the measured 1-1.5s band", pauses.all { it in 1000L..1500L })
        assertEquals("the same bus from five stations is one trip", 1, trips!!.size)
        assertEquals("the seat count every station agreed on survives the merge", 41, trips[0].seatsLeft)
        assertEquals(
            "the merged trip departs at its earliest stop",
            "2026-12-14T00:51:00",
            trips[0].departAt,
        )
    }

    @Test
    fun oneFailingPairDoesNotEmptyTheSweepAndAllFailingIsAFailure() = runBlocking {
        val source = SuperJetLiveSeatsSource(
            getJson = { url ->
                if (url.contains("station_from_id=1&")) null
                else payload(row("201662", "2026-12-14 00:55:00", 41.0, 420.0, "عبدالمنعم رياض", 5.0, "الغردقة", 18.0))
            },
            cities = { catalog() },
            pause = { },
            today = { LocalDate.of(2026, 12, 12) },
        )
        val trips = source.fetch("القاهرة", "الاسكندرية", LocalDate.of(2026, 12, 14))
        assertEquals("a station that failed does not hide the others", 1, trips!!.size)

        val dead = SuperJetLiveSeatsSource(
            getJson = { null },
            cities = { catalog() },
            pause = { },
            today = { LocalDate.of(2026, 12, 12) },
        )
        assertNull("every pair failing is a failure, not an empty route", dead.fetch("القاهرة", "الاسكندرية", LocalDate.of(2026, 12, 14)))
    }

    @Test
    fun nothingIsAskedOutsideTheWindow() = runBlocking {
        var calls = 0
        val source = SuperJetLiveSeatsSource(
            getJson = { calls += 1; payload() },
            cities = { catalog() },
            pause = { },
            today = { LocalDate.of(2026, 12, 12) },
        )
        val trips = source.fetch("القاهرة", "الاسكندرية", LocalDate.of(2027, 3, 12))
        assertTrue("outside the thirty-day window the answer is empty", trips!!.isEmpty())
        assertEquals("and no request is sent for a closed window", 0, calls)
    }

    @Test
    fun explicitBlockStopsTheSweep() = runBlocking {
        var calls = 0
        val source = SuperJetLiveSeatsSource(
            getJson = { calls += 1; throw LiveSeatsBlockedException(BusOperatorIds.SUPERJET) },
            cities = { catalog() },
            pause = { },
            today = { LocalDate.of(2026, 12, 12) },
        )
        var blocked = false
        try {
            source.fetch("القاهرة", "الاسكندرية", LocalDate.of(2026, 12, 14))
        } catch (e: LiveSeatsBlockedException) {
            blocked = true
        }
        assertTrue("an explicit block reaches the engine so the breaker opens", blocked)
        assertEquals("and the sweep stops at the first block", 1, calls)
    }

    @Test
    fun engineUsesTheSourceOwnWindow() = runBlocking {
        var clock = Instant.parse("2026-12-12T08:00:00Z")
        var fetches = 0
        val source = object : LiveSeatsSource {
            override val operator = BusOperatorIds.SUPERJET
            override val bookingUrl: String? = null
            override fun liveWindowMs(date: LocalDate, now: Instant): Long = SuperJetWindow.FAR_WINDOW_MS
            override suspend fun fetch(fromId: String, toId: String, date: LocalDate): List<LiveTrip> {
                fetches += 1
                return listOf(
                    LiveTrip(id = "t$fetches", operator = operator, fromName = fromId, toName = toId, seatsLeft = 4)
                )
            }
        }
        val engine = LiveSeatsEngine(listOf(source), now = { clock })
        val date = LocalDate.of(2026, 12, 20)
        engine.board(BusOperatorIds.SUPERJET, "5", "7", date)
        clock = clock.plusSeconds(20 * 60)
        val again = engine.board(BusOperatorIds.SUPERJET, "5", "7", date)
        assertEquals("an hour-long window keeps a twenty-minute-old board live", 1, fetches)
        assertEquals(LiveFreshness.LIVE, again.freshness)
        clock = clock.plusSeconds(45 * 60)
        engine.board(BusOperatorIds.SUPERJET, "5", "7", date)
        assertEquals("past the window it reads again", 2, fetches)
    }
}
