package eg.rafeeq.app.transit.bus

import eg.rafeeq.trains.BusAvailability
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking

/**
 * Fixtures are the VERIFIED live contract (Instinct read, 2026-12-11):
 * /api/cities shape, and the real search-trips row Airport (station 1)
 * -> Moharam Bek Alexandria (station 7), 2026-12-12, available_seats 49,
 * timeInMinutes 0. Parameter names station_from_id/station_to_id/date.
 */
class SuperJetOwnApiTest {

    private fun citiesPayload(): Map<String, Any?> = mapOf(
        "status" to true, "message" to "",
        "data" to listOf(
            mapOf(
                "id" to 19.0, "name" to "القاهرة",
                "stations" to listOf(
                    mapOf("id" to 1.0, "name" to "المطار"),
                    mapOf("id" to 3.0, "name" to "رمسيس"),
                    mapOf("id" to 4.0, "name" to "الترجمان"),
                    mapOf("id" to 6.0, "name" to "الجيزة"),
                ),
                "image" to "https://superjet-eg.com/storage/cities/cairo.png",
            ),
            mapOf(
                "id" to 24.0, "name" to "الغردقة",
                "stations" to listOf(mapOf("id" to 18.0, "name" to "الغردقة")),
            ),
        ),
    )

    @Test fun citiesParseAndExactMatchOnly() {
        val cities = SuperJetOwnNormalizers.parseCities(citiesPayload())
        assertEquals(2, cities.size)
        assertEquals("19", SuperJetOwnNormalizers.cityForPickerName(cities, "القاهره")?.id)
        // Exact normalised only: a station-qualified name never merges into the city.
        assertNull(SuperJetOwnNormalizers.cityForPickerName(cities, "القاهرة - الترجمان"))
        assertEquals(5, SuperJetOwnNormalizers.stationPlaces(cities).size)
        // Search takes STATION ids: exact station lookup, city disambiguates.
        assertEquals("1", SuperJetOwnNormalizers.stationForPickerName(cities, "المطار", "القاهرة")?.id)
        assertEquals("3", SuperJetOwnNormalizers.stationForPickerName(cities, "رمسيس")?.id)
        assertNull(SuperJetOwnNormalizers.stationForPickerName(cities, "محطة مش موجودة"))
    }

    @Test fun searchUrlUsesVerifiedStationParams() {
        assertEquals(
            "https://superjet-eg.com/api/booking/search-trips" +
                "?station_from_id=1&station_to_id=7&date=2026-12-12",
            SuperJetOwnEndpoints.searchUrl("1", "7", LocalDate.parse("2026-12-12")),
        )
    }

    /** The real verified row, verbatim fields. */
    private fun realRow(): Map<String, Any?> = mapOf(
        "id" to 212727.0, "degree_id" to 8.0,
        "from_station_id" to 1.0, "to_station_id" to 7.0,
        "price" to 330.0, "round_price" to 660.0, "back_price" to 330.0,
        "degree" to "Five stars", "fromCity" to "القاهرة", "toCity" to "الاسكندرية",
        "fromStation" to "المطار", "toStation" to "محرم بك",
        "bus_type" to "Five stars", "timeInMinutes" to 0.0,
        "available_seats" to 49.0,
        "tripTime" to "2026-12-12 12:00:00", "tripDate" to "2026-12-12",
    )

    private fun searchPayload(): Map<String, Any?> = mapOf(
        "status" to true, "message" to "",
        "data" to listOf(
            realRow(),
            mapOf(
                "id" to 212728.0, "degree_id" to 9.0,
                "from_station_id" to 1.0, "to_station_id" to 7.0,
                "price" to 450.0, "round_price" to 900.0, "back_price" to 450.0,
                "degree" to "Royal Stars", "fromCity" to "القاهرة", "toCity" to "الاسكندرية",
                "fromStation" to "المطار", "toStation" to "محرم بك",
                "bus_type" to "ROYAL", "timeInMinutes" to 210.0,
                "available_seats" to 0.0,
                "tripTime" to "2026-12-12 14:00:00", "tripDate" to "2026-12-12",
            ),
            mapOf(
                "id" to 212729.0, "degree" to "VIP", "bus_type" to "VIP",
                "fromStation" to "المطار", "toStation" to "محرم بك",
                "price" to 600.0, "timeInMinutes" to 0.0,
                // No available_seats: uncertain, never sold out.
                "tripTime" to "2026-12-12 16:00:00", "tripDate" to "2026-12-12",
            ),
            mapOf("id" to 212730.0, "available_seats" to 3.0), // no tripTime: dropped, never invented
            mapOf( // wrong day: dropped
                "id" to 212731.0, "degree" to "VIP", "bus_type" to "VIP",
                "available_seats" to 5.0,
                "tripTime" to "2026-12-13 09:00:00", "tripDate" to "2026-12-13",
            ),
        ),
    )

    @Test fun verifiedRowParsesExactly() {
        val trips = SuperJetOwnNormalizers.parseSearchTrips(
            mapOf("status" to true, "message" to "", "data" to listOf(realRow())),
            "2026-12-12", "القاهرة", "الاسكندرية",
        )
        assertEquals(1, trips.size)
        val t = trips[0]
        assertEquals("superjet-own:212727", t.id)
        assertEquals("2026-12-12T12:00:00", t.departAt)
        assertEquals(49, t.seatsLeft)
        assertEquals(BusAvailability.Available(49), t.availability())
        assertEquals(330.0, t.fareEgp!!, 0.0)
        assertEquals(660.0, t.fareRoundTripEgp!!, 0.0)
        // Canonical board spelling so mergeSeats can match Distribusion.
        assertEquals("5 stars", t.className)
        assertEquals("المطار", t.fromName)
        assertEquals("محرم بك", t.toName)
        // timeInMinutes is 0 here and is never read: no invented duration/arrival/total.
        assertNull(t.arriveAt)
        assertNull(t.durationMin)
        assertNull(t.seatsTotal)
    }

    @Test fun seatsSemanticsZeroSoldOutMissingUncertain() {
        val trips = SuperJetOwnNormalizers.parseSearchTrips(searchPayload(), "2026-12-12", "القاهرة", "الاسكندرية")
        assertEquals(3, trips.size)
        assertEquals(BusAvailability.Available(49), trips[0].availability())
        assertEquals("Royal Stars", trips[1].className) // bus_type ROYAL canonicalised
        assertEquals(BusAvailability.SoldOut, trips[1].availability())
        // Even a non-zero timeInMinutes is not turned into a duration.
        assertNull(trips[1].durationMin)
        assertNull(trips[1].arriveAt)
        assertTrue(trips[2].availability() is BusAvailability.Uncertain)
        assertNull(trips[2].seatsLeft)
    }

    @Test fun emptyAndErrorAnswersAreEmptyNotNoRoute() {
        // Past date / asymmetric pair: empty list, status true.
        assertTrue(
            SuperJetOwnNormalizers.parseSearchTrips(
                mapOf("status" to true, "message" to "", "data" to emptyList<Any>()),
                "2026-12-12", "الاسكندرية", "القاهرة",
            ).isEmpty(),
        )
        // Wrong parameter spelling answers an error: still just empty, never invented trips.
        assertTrue(
            SuperJetOwnNormalizers.parseSearchTrips(
                mapOf("status" to false, "message" to "من محطة مطلوبة"),
                "2026-12-12", "القاهرة", "الاسكندرية",
            ).isEmpty(),
        )
    }

    @Test fun mergeAttachesOnlyExactMinuteAndClass() {
        val board = listOf(
            BusTrip(
                id = "superjet:1", operator = "superjet", departAt = "2026-12-12T12:00:00",
                className = "5 stars", fromName = "Cairo", toName = "Alexandria",
                bookable = true, bookedOut = false,
            ),
            BusTrip(
                id = "superjet:2", operator = "superjet", departAt = "2026-12-12T14:00:00",
                className = "Royal Stars", fromName = "Cairo", toName = "Alexandria",
                bookable = true, bookedOut = false,
            ),
        )
        val own = SuperJetOwnNormalizers.parseSearchTrips(searchPayload(), "2026-12-12", "القاهرة", "الاسكندرية")
        val merged = SuperJetOwnNormalizers.mergeSeats(board, own)
        assertEquals(49, merged.first { it.id == "superjet:1" }.seatsLeft)
        assertEquals(BusAvailability.SoldOut, merged.first { it.id == "superjet:2" }.availability())
        // The unmatched own trip (16:00 VIP, no count) is appended, not hidden.
        assertEquals(3, merged.size)
    }

    private fun oneTrip(): List<BusTrip> = SuperJetOwnNormalizers.parseSearchTrips(
        mapOf("status" to true, "message" to "", "data" to listOf(realRow())),
        "2026-12-12", "القاهرة", "الاسكندرية",
    )

    @Test fun cacheLiveThenStaleLabelled() = runBlocking {
        var clock = Instant.parse("2026-12-12T06:00:00Z")
        var calls = 0
        val cache = SuperJetSeatCache(
            fetch = { _, _, _ -> calls++; if (calls == 1) oneTrip() else null },
            now = { clock },
        )
        val date = LocalDate.parse("2026-12-12")
        assertEquals(SeatFreshness.LIVE, cache.board("1", "7", date).freshness)
        clock = clock.plusSeconds(20 * 60)
        val stale = cache.board("1", "7", date)
        assertEquals(SeatFreshness.STALE, stale.freshness)
        assertEquals("آخر تحديث من 20 دقيقة · راجع المحطة — المقاعد تتأكد وقت الحجز", stale.staleLabelAr(clock))
        assertEquals(49, stale.trips[0].seatsLeft)
    }

    @Test fun emptyAnswerIsNeverCachedAsNoRoute() = runBlocking {
        var clock = Instant.parse("2026-12-12T06:00:00Z")
        var calls = 0
        val cache = SuperJetSeatCache(
            fetch = { _, _, _ -> calls++; if (calls == 1) emptyList() else oneTrip() },
            now = { clock },
        )
        val date = LocalDate.parse("2026-12-12")
        // Alexandria -> Ramses answers empty (asymmetric pair): served, not stored.
        val empty = cache.board("7", "3", date)
        assertTrue(empty.trips.isEmpty())
        // Past the 5s polite interval the next ask really re-fetches and
        // can find trips — empty was not frozen as "no route" for 15 min.
        clock = clock.plusSeconds(6)
        val found = cache.board("7", "3", date)
        assertEquals(2, calls)
        assertEquals(SeatFreshness.LIVE, found.freshness)
        assertEquals(49, found.trips[0].seatsLeft)
    }
}
