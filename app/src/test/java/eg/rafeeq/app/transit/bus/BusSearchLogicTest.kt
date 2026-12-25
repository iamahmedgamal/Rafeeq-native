package eg.rafeeq.app.transit.bus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * All-companies search logic: places merge by normalised name only
 * (never fuzzy), pairs respect direction flags, the time filter keeps
 * unparseable departures, board merging never invents a trip.
 */
class BusSearchLogicTest {

    private fun place(
        operator: String,
        id: String,
        name: String,
        sellsFrom: Boolean = true,
        sellsTo: Boolean = true,
        nameEn: String? = null,
    ) = BusPlace(
        id = id, name = name, region = null, operator = operator,
        sells = sellsFrom || sellsTo, sellsFrom = sellsFrom, sellsTo = sellsTo,
        nameEn = nameEn,
    )

    private val merged = mergeBusPlaces(
        linkedMapOf(
            BusOperatorIds.GOBUS to listOf(
                place(BusOperatorIds.GOBUS, "1", "القاهرة"),
                place(BusOperatorIds.GOBUS, "2", "القاهرة - الترجمان"),
                place(BusOperatorIds.GOBUS, "3", "الاسكندريه"),
                place(BusOperatorIds.GOBUS, "4", "الغردقة", sellsFrom = false),
            ),
            BusOperatorIds.SUPERJET to listOf(
                place(BusOperatorIds.SUPERJET, "EGCAI", "القاهرة", nameEn = "Cairo"),
                place(BusOperatorIds.SUPERJET, "EGALE", "الإسكندرية", nameEn = "Alexandria"),
                place(BusOperatorIds.SUPERJET, "EGHRG", "الغردقة", nameEn = "Hurghada"),
            ),
            BusOperatorIds.HIGHJET to listOf(
                place(BusOperatorIds.HIGHJET, "9", "القاهره"),
                place(BusOperatorIds.HIGHJET, "10", "شرم الشيخ"),
            ),
        ),
    )

    private fun unified(name: String): UnifiedBusPlace =
        merged.first { it.key == normaliseBusPlaceName(name) }

    @Test
    fun spellingsOfOneCityMergeAcrossCompanies() {
        val cairo = unified("القاهرة")
        assertEquals(
            setOf(BusOperatorIds.GOBUS, BusOperatorIds.SUPERJET, BusOperatorIds.HIGHJET),
            cairo.operatorIds(),
        )
        assertEquals("Cairo", cairo.nameEn)
        val alex = unified("الإسكندرية")
        assertEquals(setOf(BusOperatorIds.GOBUS, BusOperatorIds.SUPERJET), alex.operatorIds())
    }

    @Test
    fun differentlyNamedStationStaysItsOwnEntry() {
        // «القاهرة - الترجمان» is a GoBus station, not the city entry:
        // merging it into «القاهرة» would imply other companies serve it.
        val torgoman = unified("القاهرة - الترجمان")
        assertEquals(setOf(BusOperatorIds.GOBUS), torgoman.operatorIds())
    }

    @Test
    fun citiesComeFirstAndStationsSitUnderTheirCity() {
        val places = mergeBusPlaces(
            linkedMapOf(
                BusOperatorIds.HIGHJET to listOf(place(BusOperatorIds.HIGHJET, "6", "ahmed helmi")),
                BusOperatorIds.GOBUS to listOf(
                    BusPlace(
                        id = "8", name = "عبد المنعم رياض", region = "القاهرة", operator = BusOperatorIds.GOBUS,
                        sells = true, sellsFrom = true, sellsTo = true,
                    ),
                ),
                BusOperatorIds.SUPERJET to listOf(
                    BusPlace(
                        id = "EGCAI", name = "القاهرة", region = null, operator = BusOperatorIds.SUPERJET,
                        sells = true, sellsFrom = true, sellsTo = true,
                        nameEn = "Cairo", cityCode = "EGCAI",
                    ),
                ),
            ),
        )
        // The picker opens on the name a person knows: a city row, never a Latin stop that sorts first.
        assertEquals("القاهرة", places.first().displayName)
        assertTrue(places.first().isCity)
        // A company's own station keeps its city, so the list can show it under that city.
        val station = places.first { it.displayName == "عبد المنعم رياض" }
        assertTrue(!station.isCity)
        assertEquals(normaliseBusPlaceName("القاهرة"), station.regionKey)
        assertEquals("القاهرة", station.regionName)
        // A stop that belongs to no published region stays last.
        assertEquals("ahmed helmi", places.last().displayName)
    }

    @Test
    fun pairsRespectDirectionFlagsAndCompanyCoverage() {
        val cairo = unified("القاهرة")
        val alex = unified("الإسكندرية")
        val hurghada = unified("الغردقة")
        assertEquals(
            listOf("1" to "3"),
            busPlacePairs(cairo, alex, BusOperatorIds.GOBUS).map { it.first.id to it.second.id },
        )
        // GoBus does not sell departures from Hurghada here: no pairs,
        // which the screen reports as no-match, never as no-service.
        assertTrue(busPlacePairs(hurghada, cairo, BusOperatorIds.GOBUS).isEmpty())
        // High Jet has no Alexandria place under this name.
        assertTrue(busPlacePairs(cairo, alex, BusOperatorIds.HIGHJET).isEmpty())
        assertEquals(
            listOf("EGCAI" to "EGHRG"),
            busPlacePairs(cairo, hurghada, BusOperatorIds.SUPERJET).map { it.first.id to it.second.id },
        )
    }

    @Test
    fun verifiedRegionIsBothASelectableCityAndSeparateTerminal() {
        val terminal = BusPlace("15", "مكتب جرجا", "جرجا", BusOperatorIds.GOBUS, true, true, true)
        val places = mergeBusPlaces(mapOf(BusOperatorIds.GOBUS to listOf(terminal)))
        val city = places.first { it.key == normaliseBusPlaceName("جرجا") }
        assertTrue(city.isCity)
        assertEquals(listOf("15"), city.placesFor(BusOperatorIds.GOBUS).map { it.id })
        assertEquals(2, places.size)
    }

    @Test
    fun availableOnlyRequiresFreshRealBookableVerdict() {
        val at = Instant.parse("2026-12-25T00:00:00Z")
        val ready = trip("ready", "2026-12-26T06:00:00").copy(seatsLeft = 3)
        assertTrue(busTripConfirmedAvailable(ready, at, at.plusSeconds(119)))
        assertTrue(!busTripConfirmedAvailable(ready, at, at.plusSeconds(120)))
        assertTrue(!busTripConfirmedAvailable(ready.copy(seatsLeft = 0), at, at))
        assertTrue(!busTripConfirmedAvailable(ready.copy(seatsLeft = null), at, at))
        assertTrue(busTripConfirmedAvailable(ready.copy(seatsLeft = null, bookedOut = false), at, at))
        assertTrue(!busTripConfirmedAvailable(ready.copy(bookable = false), at, at))
        assertTrue(!busTripConfirmedAvailable(ready.copy(originKind = BusTripOrigin.SNAPSHOT), at, at))
    }

    private fun trip(id: String, departAt: String?, fare: Double? = 100.0) = BusTrip(
        id = id, operator = BusOperatorIds.GOBUS,
        departAt = departAt, arriveAt = departAt,
        fromName = "القاهرة", toName = "الإسكندرية",
        fareEgp = fare, bookable = true,
    )

    @Test
    fun timeFilterKeepsBoundaryAndUnparseable() {
        val trips = listOf(
            trip("a", "2026-12-12T06:00:00"),
            trip("b", "2026-12-12T08:00:00"),
            trip("c", null),
            trip("d", "not-a-time"),
        )
        assertEquals(trips, filterBusTripsByDepartAfter(trips, null))
        assertEquals(
            listOf("b", "c", "d"),
            filterBusTripsByDepartAfter(trips, 8 * 60).map { it.id },
        )
        assertEquals(8 * 60 + 5, busDepartMinutesOfDay("2026-12-12T08:05:00"))
        assertNull(busDepartMinutesOfDay("2026-12-12T25:00:00"))
        assertNull(busDepartMinutesOfDay(null))
    }

    @Test
    fun sortPutsTimelessLastThenCheapest() {
        val sorted = sortBusTrips(
            listOf(
                trip("late", "2026-12-12T09:00:00", 300.0),
                trip("timeless", null, 100.0),
                trip("early-nofare", "2026-12-12T08:00:00", null),
                trip("early", "2026-12-12T08:00:00", 200.0),
            ),
        )
        assertEquals(listOf("early", "early-nofare", "late", "timeless"), sorted.map { it.id })
    }

    @Test
    fun mergingBoardsDedupesAndLiveWins() {
        val live1 = BusBoardState.Live(
            listOf(trip("x", "2026-12-12T09:00:00"), trip("y", "2026-12-12T07:00:00")),
            BusOperatorIds.GOBUS, Instant.EPOCH, "https://example.invalid/book",
        )
        val live2 = BusBoardState.Live(
            listOf(trip("x", "2026-12-12T09:00:00")),
            BusOperatorIds.GOBUS, Instant.EPOCH, "https://example.invalid/book",
        )
        val unavailable = BusBoardState.Unavailable(BusOperatorIds.GOBUS, "سبب", "")
        val mergedBoard = mergeOperatorBoards(BusOperatorIds.GOBUS, listOf(unavailable, live1, live2))
        assertTrue(mergedBoard is BusBoardState.Live)
        assertEquals(
            listOf("y", "x"),
            (mergedBoard as BusBoardState.Live).trips.map { it.id },
        )
        // All-empty live stays an empty LIVE board: no trips that day,
        // never sold out and never an error.
        val emptyLive = BusBoardState.Live(
            emptyList(), BusOperatorIds.BLUEBUS, Instant.EPOCH, "https://example.invalid/book",
        )
        val mergedEmpty = mergeOperatorBoards(BusOperatorIds.BLUEBUS, listOf(emptyLive))
        assertTrue(mergedEmpty is BusBoardState.Live)
        assertTrue((mergedEmpty as BusBoardState.Live).trips.isEmpty())
    }
}
