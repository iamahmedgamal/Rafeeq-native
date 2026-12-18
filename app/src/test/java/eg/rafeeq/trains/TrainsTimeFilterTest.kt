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
}
