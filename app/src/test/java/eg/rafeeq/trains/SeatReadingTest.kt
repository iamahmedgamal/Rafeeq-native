package eg.rafeeq.trains

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/** Manual checks now share the board and map 120-second freshness rule. */
class SeatReadingTest {

    private val read = Instant.parse("2026-12-20T12:40:00Z")

    @Test fun freshBeforeTwoMinutes() {
        assertFalse(SeatReading.isStale(read, read))
        assertFalse(SeatReading.isStale(read, read.plusSeconds(60)))
        assertFalse(SeatReading.isStale(read, read.plusSeconds(119)))
    }

    @Test fun staleAtTwoMinutesOrFromFuture() {
        assertTrue(SeatReading.isStale(read, read.plusSeconds(120)))
        assertTrue(SeatReading.isStale(read, read.plusSeconds(4 * 3600)))
        assertTrue(SeatReading.isStale(read, read.minusSeconds(1)))
    }
}
