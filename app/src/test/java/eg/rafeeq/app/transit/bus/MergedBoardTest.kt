package eg.rafeeq.app.transit.bus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * The one merged list has to keep the truth rules the per-company list already had: an unknown duration or fare sorts
 * last and stays visible, a dated sample never ranks beside a live price, and nothing reorders unstably.
 */
class MergedBoardTest {

    private fun trip(
        id: String,
        operator: String = "gobus",
        departAt: String? = "2026-12-13T08:00:00",
        durationMin: Int? = 240,
        fareEgp: Double? = 200.0,
        fromLat: Double? = null,
        fromLon: Double? = null,
    ) = BusTrip(
        id = id,
        operator = operator,
        departAt = departAt,
        durationMin = durationMin,
        fromName = "القاهرة",
        toName = "الإسكندرية",
        fareEgp = fareEgp,
        bookable = true,
        fromLatitude = fromLat,
        fromLongitude = fromLon,
    )

    private fun live(name: String, operator: String, trips: List<BusTrip>) =
        BusViewModel.OperatorGroup(
            operatorId = operator,
            nameAr = name,
            state = BusBoardState.Live(trips, operator, Instant.parse("2026-12-13T06:00:00Z"), "https://example/$operator"),
        )

    @Test fun `every live company lands in one list and keeps its own name`() {
        val board = mergeBoard(
            listOf(
                live("جو باص", "gobus", listOf(trip("gobus:1"))),
                live("هاي جيت", "highjet", listOf(trip("highjet:1", operator = "highjet"))),
            ),
        )
        assertEquals(2, board.rows.size)
        assertEquals(2, board.companiesWithTrips)
        assertEquals(listOf("جو باص", "هاي جيت"), board.rows.map { it.companyNameAr })
        assertEquals("https://example/gobus", board.rows.first().bookUrl)
    }

    @Test fun `the same trip twice is one row`() {
        val t = trip("gobus:1")
        val board = mergeBoard(listOf(live("جو باص", "gobus", listOf(t, t))))
        assertEquals(1, board.rows.size)
    }

    @Test fun `a dated sample never ranks beside a live price`() {
        val sample = BusViewModel.OperatorGroup(
            operatorId = "highjet",
            nameAr = "هاي جيت",
            state = BusBoardState.Snapshot(
                trips = listOf(trip("snapshot:1", operator = "highjet", fareEgp = 90.0)),
                operator = "highjet",
                travelDate = "2026-12-10",
                fetchedAt = "2026-12-10",
                bookUrl = "https://example/highjet",
            ),
        )
        val board = mergeBoard(listOf(live("جو باص", "gobus", listOf(trip("gobus:1", fareEgp = 200.0))), sample))
        assertEquals(listOf("gobus:1"), board.rows.map { it.trip.id })
        assertEquals(1, board.asides.size)
        assertTrue(board.asides.first().reasonAr.contains("2026-12-10"))
    }

    @Test fun `a company with no matching station says so instead of disappearing`() {
        val noMatch = BusViewModel.OperatorGroup(
            operatorId = "bluebus", nameAr = "بلو باص", state = null, noMatch = true,
        )
        val board = mergeBoard(listOf(noMatch))
        assertTrue(board.isEmpty)
        assertEquals(1, board.asides.size)
        assertTrue(board.asides.first().reasonAr.contains("مش معناه إنها مش بتخدمه"))
    }

    @Test fun `price order is cheapest first and unknown fares go last`() {
        val rows = mergeBoard(
            listOf(
                live(
                    "جو باص", "gobus",
                    listOf(
                        trip("a", fareEgp = 300.0),
                        trip("b", fareEgp = null),
                        trip("c", fareEgp = 150.0),
                    ),
                ),
            ),
        ).rows
        assertEquals(listOf("c", "a", "b"), sortMerged(rows, BusSortMode.PRICE).map { it.trip.id })
    }

    @Test fun `duration order puts the operator that published no duration last, not guessed`() {
        val rows = mergeBoard(
            listOf(
                live(
                    "جو باص", "gobus",
                    listOf(
                        trip("slow", durationMin = 400),
                        trip("unknown", durationMin = null),
                        trip("fast", durationMin = 200),
                    ),
                ),
            ),
        ).rows
        val sorted = sortMerged(rows, BusSortMode.DURATION)
        assertEquals(listOf("fast", "slow", "unknown"), sorted.map { it.trip.id })
        assertNull(sorted.last().trip.durationMin)
    }

    @Test fun `departure order puts timeless rows last then the cheapest`() {
        val rows = mergeBoard(
            listOf(
                live(
                    "جو باص", "gobus",
                    listOf(
                        trip("late", departAt = "2026-12-13T20:00:00", fareEgp = 100.0),
                        trip("timeless", departAt = null, fareEgp = 50.0),
                        trip("early", departAt = "2026-12-13T06:00:00", fareEgp = 300.0),
                    ),
                ),
            ),
        ).rows
        assertEquals(listOf("early", "late", "timeless"), sortMerged(rows, BusSortMode.DEPARTURE).map { it.trip.id })
    }

    @Test fun `nearest order ranks by straight-line distance and puts rows without coordinates last`() {
        val rows = mergeBoard(
            listOf(
                live(
                    "جو باص", "gobus",
                    listOf(
                        trip("far", fromLat = 31.2, fromLon = 29.9),
                        trip("near", fromLat = 30.05, fromLon = 31.24),
                        trip("nopin"),
                    ),
                ),
            ),
            origin = 30.04 to 31.23,
        ).rows
        assertEquals(listOf("near", "far", "nopin"), sortMerged(rows, BusSortMode.NEAREST).map { it.trip.id })
    }

    @Test fun `without a position fix the nearest order is departure order and says so`() {
        val board = mergeBoard(
            listOf(live("جو باص", "gobus", listOf(trip("b", departAt = "2026-12-13T09:00:00"), trip("a", departAt = "2026-12-13T07:00:00")))),
        )
        assertTrue(board.nearestUnavailable)
        assertEquals(listOf("a", "b"), sortMerged(board.rows, BusSortMode.NEAREST, board.nearestUnavailable).map { it.trip.id })
    }

    @Test fun `the depart-after filter applies to the merged list, not only per company`() {
        val board = mergeBoard(
            listOf(
                live("جو باص", "gobus", listOf(trip("morning", departAt = "2026-12-13T07:00:00"))),
                live("هاي جيت", "highjet", listOf(trip("night", operator = "highjet", departAt = "2026-12-13T21:00:00"))),
            ),
            afterMinutes = 18 * 60,
        )
        assertEquals(listOf("night"), board.rows.map { it.trip.id })
        assertEquals(1, board.companiesWithTrips)
        assertEquals(1, board.companiesEmpty)
    }

    @Test fun `the summary counts the rows and names what could not be counted`() {
        val board = mergeBoard(
            listOf(
                live("جو باص", "gobus", listOf(trip("a", durationMin = null), trip("b", fareEgp = null))),
            ),
        )
        val line = mergedSummaryAr(board)
        assertTrue(line, line.contains("2 رحلة"))
        assertTrue(line, line.contains("بدون مدة معلنة"))
        assertTrue(line, line.contains("بدون سعر معلن"))
    }
}
