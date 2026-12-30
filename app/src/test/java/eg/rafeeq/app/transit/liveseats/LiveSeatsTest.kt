package eg.rafeeq.app.transit.liveseats

import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LiveSeatsTest {

    // ── ENR fixture: trimmed from the verified 2026-12-11 answer ──
    private fun enrPayload(): Any = listOf(
        mapOf(
            "steps" to listOf(
                mapOf(
                    "availableSeats" to 62.0,
                    "fromDate" to "2026-12-13T04:00:00.000+02:00",
                    "finishDate" to "2026-12-13T07:50:00.000+02:00",
                    "train" to mapOf("name" to "163"),
                    "from" to mapOf("localizationMap" to mapOf("ar" to "القاهره")),
                    "to" to mapOf("localizationMap" to mapOf("ar" to "الاسكندريه")),
                    "faresMap" to emptyMap<String, Any>(),
                ),
            ),
        ),
        mapOf(
            "steps" to listOf(
                mapOf(
                    "availableSeats" to 0.0,
                    "fromDate" to "2026-12-13T06:00:00.000+02:00",
                    "finishDate" to "2026-12-13T09:00:00.000+02:00",
                    "train" to mapOf("name" to "2007"),
                ),
            ),
        ),
    )

    @Test
    fun enrParsesVerifiedShape() {
        val trips = EnrLiveNormalizers.parseSearch(enrPayload(), "2026-12-13", "القاهرة", "الإسكندرية")
        assertEquals(2, trips.size)
        assertEquals(62, trips[0].seatsLeft)
        assertEquals(SeatsState.KNOWN, trips[0].seatsState)
        assertEquals(0, trips[1].seatsLeft)
        assertEquals(SeatsState.SOLD_OUT, trips[1].seatsState)
        assertNull(trips[0].fareEgp) // faresMap empty, startingPrice unit unverified: never invented
    }

    /** A sold-out train that still sells standing places says so: the operator's field is standAvailableSeats. */
    @Test
    fun enrReadsStandingPlaces() {
        val payload = listOf(
            mapOf(
                "steps" to listOf(
                    mapOf(
                        "availableSeats" to 0.0,
                        "standAvailableSeats" to 14.0,
                        "fromDate" to "2026-12-13T06:00:00.000+02:00",
                        "finishDate" to "2026-12-13T09:00:00.000+02:00",
                        "train" to mapOf("name" to "2007"),
                    ),
                ),
            ),
        )
        val trip = EnrLiveNormalizers.parseSearch(payload, "2026-12-13", "القاهرة", "الإسكندرية").single()
        assertEquals(0, trip.seatsLeft)
        assertEquals(14, trip.standingLeft)
        assertEquals(SeatsState.STANDING_ONLY, trip.seatsState)
    }

    @Test
    fun enrUrlCarriesSkipPlaces() {
        val url = EnrLiveEndpoints.searchUrl("606534187276566625", "606535384603557938", LocalDate.of(2026, 12, 13))
        assertTrue(url.contains("skip_places_information=true"))
        assertTrue(url.contains("departureDate=2026-12-13"))
        assertTrue(url.contains("project=enr"))
    }

    @Test
    fun enrStationMappingHonest() {
        assertEquals("606534187276566625", EnrLiveNormalizers.stationIdForPickerName("القاهرة"))
        assertNull(EnrLiveNormalizers.stationIdForPickerName("محطة مش موجودة"))
    }

    // ── GoBus fixtures: regions verified shape; trips RemainChairs shape ──
    private fun goBusRegions(): Any = listOf(
        mapOf(
            "TripRegion_Code" to 2.0,
            "TripRegion_NameA" to "القاهرة",
            "Stations" to listOf(
                mapOf(
                    "Code" to 8.0, "NameA" to "عبد المنعم رياض", "NameE" to "Tahrir",
                    "IsShowFromWeb_Cust_From" to true, "IsShowFromWeb_Cust_To" to true,
                ),
                mapOf(
                    "Code" to 615.0, "NameA" to "هايبر وان", "NameE" to "Hyper one",
                    "IsShowFromWeb_Cust_From" to false, "IsShowFromWeb_Cust_To" to false,
                ),
            ),
        ),
    )

    @Test
    fun goBusRegionsAndMapping() {
        val regions = GoBusLiveNormalizers.parseRegions(goBusRegions())
        assertEquals(1, regions.size)
        assertEquals("8", GoBusLiveNormalizers.stationForPickerName(regions, "عبد المنعم رياض")?.code)
        // Not sold on web in either direction: never offered.
        assertNull(GoBusLiveNormalizers.stationForPickerName(regions, "هايبر وان"))
        // Region name is not a station.
        assertNull(GoBusLiveNormalizers.stationForPickerName(regions, "القاهرة"))
    }

    @Test
    fun goBusTripsSeats() {
        val payload = listOf(
            mapOf("RemainChairs" to 12.0, "TotalChairs" to 49.0, "DepartureTime" to "2026-12-13T08:00:00"),
            mapOf("RemainChairs" to 0.0, "TotalChairs" to 49.0, "DepartureTime" to "2026-12-13T09:00:00"),
            mapOf("DepartureTime" to "2026-12-13T10:00:00"),
        )
        val trips = GoBusLiveNormalizers.parseTrips(payload, "القاهرة", "الغردقة", LocalDate.of(2026, 12, 13))
        assertEquals(3, trips.size)
        assertEquals(12, trips[0].seatsLeft)
        assertEquals(SeatsState.SOLD_OUT, trips[1].seatsState)
        assertNull(trips[2].seatsLeft)
        assertEquals(SeatsState.UNCERTAIN, trips[2].seatsState)
    }

    @Test
    fun goBusDateIsDayMonthYear() {
        val url = GoBusLiveEndpoints.tripsUrl("8", "20", LocalDate.of(2026, 12, 13))
        assertTrue(url.contains("tripDate=13/12/2026"))
    }

    // ── Engine: cache, empty-never-cached, breaker, source isolation ──
    private class FakeSource(
        override val operator: String,
        var answer: List<LiveTrip>?,
        var blocked: Boolean = false,
    ) : LiveSeatsSource {
        override val bookingUrl = "https://example.invalid"
        var calls = 0
        override suspend fun fetch(fromId: String, toId: String, date: LocalDate): List<LiveTrip>? {
            calls++
            if (blocked) throw LiveSeatsBlockedException(operator)
            return answer
        }
    }

    private fun trip(seats: Int) = LiveTrip(
        id = "x", operator = "gobus", fromName = "أ", toName = "ب", seatsLeft = seats,
    )

    @Test
    fun engineCachesAndIsolatesSources() = runBlocking {
        var clock = Instant.parse("2026-12-11T20:00:00Z")
        val go = FakeSource("gobus", listOf(trip(5)))
        val enr = FakeSource("enr", null, blocked = true)
        val engine = LiveSeatsEngine(listOf(go, enr)) { clock }
        val date = LocalDate.of(2026, 12, 13)

        val first = engine.board("gobus", "8", "20", date)
        assertEquals(LiveFreshness.LIVE, first.freshness)
        clock = clock.plusSeconds(60)
        engine.board("gobus", "8", "20", date)
        assertEquals(1, go.calls) // cached inside live window

        val blocked = engine.board("enr", "1", "2", date)
        assertEquals(LiveFreshness.UNAVAILABLE, blocked.freshness)
        assertTrue(engine.isBreakerOpen("enr"))
        clock = clock.plusSeconds(3600)
        engine.board("enr", "1", "2", date)
        assertEquals(1, enr.calls) // no auto-retry after explicit block

        // GoBus unaffected by ENR breaker; stale labelled after window.
        val stale = engine.board("gobus", "8", "20", date)
        assertTrue(stale.freshness == LiveFreshness.LIVE || stale.freshness == LiveFreshness.STALE)
    }

    @Test
    fun engineNeverCachesEmpty() = runBlocking {
        var clock = Instant.parse("2026-12-11T20:00:00Z")
        val go = FakeSource("gobus", emptyList())
        val engine = LiveSeatsEngine(listOf(go)) { clock }
        val date = LocalDate.of(2026, 12, 13)
        val empty = engine.board("gobus", "8", "20", date)
        assertEquals(LiveFreshness.LIVE, empty.freshness)
        assertTrue(empty.trips.isEmpty())
        go.answer = listOf(trip(3))
        clock = clock.plusSeconds(10) // past polite interval
        val filled = engine.board("gobus", "8", "20", date)
        assertEquals(3, filled.trips.single().seatsLeft)
        assertEquals(2, go.calls)
    }
}
