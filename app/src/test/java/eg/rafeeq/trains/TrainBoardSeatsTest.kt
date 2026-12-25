package eg.rafeeq.trains

import org.junit.Assert.*
import org.junit.Test
import java.time.Instant
import java.time.LocalDate

class TrainBoardSeatsTest {
    private val read = Instant.parse("2026-12-25T17:08:00Z")
    private val train = Train("1", null, EnrStation("القاهرة", "CAIRO", "1", "1"),
        EnrStation("الإسكندرية", "ALEXANDRIA", "2", "2"), LocalDate.of(2026, 12, 26),
        "2026-12-26T08:00:00+02:00", "2026-12-26T10:00:00+02:00", 120,
        listOf(TrainClassAvailability("AC 1", 8, 100.0), TrainClassAvailability("AC 2", 0, 200.0)),
        8, true, source = SourceAttribution("official", null, read))

    @Test fun positiveCountSameClassAndFilter() {
        assertEquals(TrainBoardSeats(TrainBoardSeatKind.AVAILABLE, 8), boardSeats(train, "", true))
        assertTrue(matchesBoardAvailability(train, "AC 1", true, true))
        assertFalse(matchesBoardAvailability(train, "AC 2", true, true))
        assertEquals(TrainBoardSeatKind.COUNTER_ZERO, boardSeats(train, "AC 2", true).kind)
    }
    @Test fun explicitSoldOutNotInferredFromZero() {
        val row = train.copy(classes = listOf(TrainClassAvailability("AC 1", 0, 100.0, true)), totalSeats = 0)
        assertEquals(TrainBoardSeatKind.SOLD_OUT, boardSeats(row, "", true).kind)
        assertFalse(matchesBoardAvailability(row, "", true, true))
    }
    @Test fun aggregateFromExactRouteNeverAnswersSpecificClass() {
        val aggregate = train.copy(classes = emptyList(), totalSeats = 135, aggregateSeats = 135)
        assertEquals(TrainBoardSeats(TrainBoardSeatKind.AVAILABLE, 135), boardSeats(aggregate, "", true))
        assertTrue(matchesBoardAvailability(aggregate, "", true, true))
        assertFalse(matchesBoardAvailability(aggregate, "AC 1", true, true))
        assertEquals(TrainBoardSeatKind.UNKNOWN, boardSeats(aggregate, "AC 1", true).kind)
    }
    @Test fun staleOfflineOrUnknownCannotPassAvailableOnly() {
        assertFalse(matchesBoardAvailability(train, "", true, false))
        assertTrue(matchesBoardAvailability(train, "", false, false))
        assertEquals(TrainBoardSeatKind.UNKNOWN, boardSeats(train, "", false).kind)
        assertEquals(TrainBoardSeatKind.UNKNOWN, boardSeats(train.copy(onSale = false), "", true).kind)
        assertFalse(matchesBoardAvailability(train.copy(classes = emptyList(), totalSeats = 0), "", true, true))
    }
    @Test fun strictFreshnessBoundary() {
        assertTrue(bookingSeatsFresh(read, read.plusSeconds(119)))
        assertFalse(bookingSeatsFresh(read, read.plusSeconds(120)))
        assertFalse(bookingSeatsFresh(read, read.minusSeconds(1)))
    }
    @Test fun explicitAggregateZeroAndSoldoutRemainDifferent() {
        val aggregate = train.copy(classes = emptyList(), totalSeats = 0, aggregateSeats = 0)
        assertEquals(TrainBoardSeatKind.COUNTER_ZERO, boardSeats(aggregate, "", true).kind)
        assertEquals(TrainBoardSeatKind.SOLD_OUT, boardSeats(aggregate.copy(aggregateSoldOut = true), "", true).kind)
    }
}
