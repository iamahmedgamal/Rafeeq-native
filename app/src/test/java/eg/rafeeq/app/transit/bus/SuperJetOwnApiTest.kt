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
 * Fixture shapes: /api/cities is the verified live shape (2026-12-11).
 * search-trips rows are built from Instinct's documented field
 * (`available_seats`) plus assumed Laravel spellings — flagged
 * unverified in SuperJetOwnApi.kt until one real answer is diffed.
 */
class SuperJetOwnApiTest {

    private fun citiesPayload(): Map<String, Any?> = mapOf(
        "status" to true, "message" to "",
        "data" to listOf(
            mapOf(
                "id" to 19.0, "name" to "القاهرة",
                "stations" to listOf(
                    mapOf("id" to 1.0, "name" to "المطار"),
                    mapOf("id" to 4.0, "name" to "الترجمان"),
                ),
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
        assertEquals(3, SuperJetOwnNormalizers.stationPlaces(cities).size)
    }

    private fun searchPayload(): Map<String, Any?> = mapOf(
        "status" to true,
        "data" to listOf(
            mapOf(
                "id" to 101.0, "departure_time" to "2026-12-12 08:30:00",
                "arrival_time" to "2026-12-12 14:30:00", "price" to 485.0,
                "class_name" to "VIP", "available_seats" to 7.0,
            ),
            mapOf(
                "id" to 102.0, "departure_time" to "2026-12-12 10:00:00",
                "class_name" to "5 stars", "available_seats" to 0.0,
            ),
            mapOf(
                "id" to 103.0, "departure_time" to "2026-12-12 12:00:00",
                "class_name" to "Royal Stars",
            ),
            mapOf("id" to 104.0, "available_seats" to 3.0), // no time: dropped, never invented
        ),
    )

    @Test fun seatsSemanticsZeroSoldOutMissingUncertain() {
        val trips = SuperJetOwnNormalizers.parseSearchTrips(searchPayload(), "2026-12-12", "القاهرة", "الغردقة")
        assertEquals(3, trips.size)
        assertEquals(BusAvailability.Available(7), trips[0].availability())
        assertEquals(BusAvailability.SoldOut, trips[1].availability())
        assertTrue(trips[2].availability() is BusAvailability.Uncertain)
        assertNull(trips[2].seatsLeft)
    }

    @Test fun mergeAttachesOnlyExactMinuteAndClass() {
        val board = listOf(
            BusTrip(
                id = "superjet:1", operator = "superjet", departAt = "2026-12-12T08:30:00",
                className = "VIP", fromName = "Cairo", toName = "Hurghada",
                bookable = true, bookedOut = false,
            ),
            BusTrip(
                id = "superjet:2", operator = "superjet", departAt = "2026-12-12T10:00:00",
                className = "5 stars", fromName = "Cairo", toName = "Hurghada",
                bookable = true, bookedOut = false,
            ),
        )
        val own = SuperJetOwnNormalizers.parseSearchTrips(searchPayload(), "2026-12-12", "القاهرة", "الغردقة")
        val merged = SuperJetOwnNormalizers.mergeSeats(board, own)
        assertEquals(7, merged.first { it.id == "superjet:1" }.seatsLeft)
        assertEquals(BusAvailability.SoldOut, merged.first { it.id == "superjet:2" }.availability())
        // The unmatched own trip (12:00 Royal Stars, no count) is appended, not hidden.
        assertEquals(3, merged.size)
    }

    @Test fun cacheLiveThenStaleLabelled() = runBlocking {
        var clock = Instant.parse("2026-12-12T06:00:00Z")
        var calls = 0
        val cache = SuperJetSeatCache(
            fetch = { _, _, _ -> calls++; if (calls == 1) emptyList() else null },
            now = { clock },
        )
        val date = LocalDate.parse("2026-12-12")
        assertEquals(SeatFreshness.LIVE, cache.board("19", "24", date).freshness)
        clock = clock.plusSeconds(20 * 60)
        val stale = cache.board("19", "24", date)
        assertEquals(SeatFreshness.STALE, stale.freshness)
        assertEquals("آخر تحديث من 20 دقيقة", stale.staleLabelAr(clock))
    }
}
