package eg.rafeeq.trains

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

/**
 * The departure-time filter: at/after in Cairo wall-clock, unparseable
 * departures kept, null filter keeps everything.
 */
class TrainsTimeFilterTest {

    private val cairo = EnrStations.findById("606534187276566625")!!
    private val alex = EnrStations.findById("606535384603557938")!!

    private fun train(number: String, departIso: String) = Train(
        number = number,
        typeAr = null,
        from = cairo,
        to = alex,
        date = LocalDate.of(2026, 12, 12),
        departIso = departIso,
        arriveIso = departIso,
        durationMin = 180,
        classes = emptyList(),
        totalSeats = 0,
        onSale = true,
        source = SourceAttribution(labelAr = "test", url = null, readAt = Instant.EPOCH),
    )

    /** For the sort tests: a train with a duration and, optionally, one priced class. */
    private fun train(number: String, departIso: String, durationMin: Int, fare: Double? = 250.0) = Train(
        number = number,
        typeAr = null,
        from = cairo,
        to = alex,
        date = LocalDate.of(2026, 12, 12),
        departIso = departIso,
        arriveIso = departIso,
        durationMin = durationMin,
        classes = fare?.let { listOf(TrainClassAvailability(code = "AC 2", seatsRemaining = 10, fareEgp = it)) } ?: emptyList(),
        totalSeats = 10,
        onSale = true,
        source = SourceAttribution(labelAr = "test", url = null, readAt = Instant.EPOCH),
    )

    private val board = listOf(
        train("1", "2026-12-12T06:00:00+02:00"),
        train("2", "2026-12-12T08:00:00+02:00"),
        train("3", "2026-12-12T08:30:00+02:00"),
        train("4", "2026-12-12T23:45:00+02:00"),
        train("5", "not-a-time"),
    )

    @Test
    fun nullFilterKeepsEverything() {
        assertEquals(board, filterByDepartAfter(board, null))
    }

    @Test
    fun atOrAfterKeepsTheBoundaryTrain() {
        val kept = filterByDepartAfter(board, 8 * 60).map { it.number }
        assertEquals(listOf("2", "3", "4", "5"), kept)
    }

    @Test
    fun unparseableDepartureIsKeptNeverHidden() {
        val kept = filterByDepartAfter(board, 23 * 60 + 59).map { it.number }
        assertEquals(listOf("5"), kept)
    }

    @Test
    fun minutesAreCairoWallClock() {
        // 06:00 UTC is 08:00 in Cairo (UTC+2 in December).
        assertEquals(8 * 60, departMinutesOfDay("2026-12-12T06:00:00Z"))
        assertNull(departMinutesOfDay("garbage"))
    }

    @Test
    fun formatIsWesternDigitsHhMm() {
        assertEquals("08:05", formatMinutesOfDay(8 * 60 + 5))
        assertEquals("23:45", formatMinutesOfDay(23 * 60 + 45))
    }

    // ── sort + day parts (Muse, 20 Dec) ──────────────────────────────────────────────────────────────────

    @Test fun nearestKeepsTheBoardOrderAndPutsUnreadableTimesLast() {
        val board = listOf(train("3", "2026-12-12T09:00:00+02:00", 200), train("1", "2026-12-12T06:30:00+02:00", 300),
            train("2", "garbage", 100))
        assertEquals(listOf("1", "3", "2"), sortTrains(board, TrainSort.NEAREST).map { it.number })
    }

    @Test fun fastestSortsByDuration() {
        val board = listOf(train("3", "2026-12-12T09:00:00+02:00", 200), train("1", "2026-12-12T06:30:00+02:00", 300),
            train("2", "2026-12-12T08:00:00+02:00", 100))
        assertEquals(listOf("2", "3", "1"), sortTrains(board, TrainSort.FASTEST).map { it.number })
    }

    @Test fun cheapestSortsByFareAndPutsAFarelessTrainLast() {
        val board = listOf(
            train("3", "2026-12-12T09:00:00+02:00", 200, fare = 500.0),
            train("1", "2026-12-12T06:30:00+02:00", 300, fare = 250.0),
            train("2", "2026-12-12T08:00:00+02:00", 100, fare = null),
        )
        assertEquals(listOf("1", "3", "2"), sortTrains(board, TrainSort.CHEAPEST).map { it.number })
    }

    @Test fun dayPartsUseMusesEdgesAndHalfOpenRanges() {
        assertEquals(listOf(4 * 60, 7 * 60), DAY_PARTS[0].let { listOf(it.fromMinutes, it.toMinutes) })
        assertEquals(listOf(7 * 60, 12 * 60), DAY_PARTS[1].let { listOf(it.fromMinutes, it.toMinutes) })
        assertEquals(listOf(12 * 60, 17 * 60), DAY_PARTS[2].let { listOf(it.fromMinutes, it.toMinutes) })
        assertEquals(listOf(17 * 60, 24 * 60), DAY_PARTS[3].let { listOf(it.fromMinutes, it.toMinutes) })
        val board = listOf(
            train("fajr", "2026-12-12T04:30:00+02:00", 100),
            train("morning", "2026-12-12T07:00:00+02:00", 100),
            train("afternoon", "2026-12-12T12:00:00+02:00", 100),
            train("evening", "2026-12-12T17:00:00+02:00", 100),
            train("night", "2026-12-12T23:59:00+02:00", 100),
        )
        assertEquals(listOf("fajr"), filterByDayPart(board, DAY_PARTS[0]).map { it.number })
        assertEquals(listOf("morning"), filterByDayPart(board, DAY_PARTS[1]).map { it.number })
        assertEquals(listOf("afternoon"), filterByDayPart(board, DAY_PARTS[2]).map { it.number })
        assertEquals(listOf("evening", "night"), filterByDayPart(board, DAY_PARTS[3]).map { it.number })
        assertEquals(board, filterByDayPart(board, null))
    }
}
