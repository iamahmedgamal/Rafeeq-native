package eg.rafeeq.trains

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** A seat count is live for half an hour, then it says it is not (main, 20 Dec). */
class SeatReadingTest {

    private val read = Instant.parse("2026-12-20T12:40:00Z")

    @Test fun freshUpToHalfAnHour() {
        assertFalse(SeatReading.isStale(read, read))
        assertFalse(SeatReading.isStale(read, read.plusSeconds(29 * 60)))
        assertFalse(SeatReading.isStale(read, read.plusSeconds(30 * 60)))
    }

    @Test fun stalePastHalfAnHour() {
        assertTrue(SeatReading.isStale(read, read.plusSeconds(31 * 60)))
        assertTrue(SeatReading.isStale(read, read.plusSeconds(4 * 3600)))
    }
}
