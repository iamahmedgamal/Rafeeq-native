package eg.rafeeq.trains

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * One clock on the trains screen. The bookable cards printed the ticket clock and the timetable rows printed
 * 24-hour times, so the same screen showed «9:55 م» next to «00:30» (21 December, Ahmed's screenshots). These pin
 * the format both now use, including the two shapes that made the split visible.
 */
class TrainClockTest {
    private val cairo: ZoneId = ZoneId.of("Africa/Cairo")

    private fun at(hour: Int, minute: Int): String =
        TrainClock.of(ZonedDateTime.of(2026, 12, 21, hour, minute, 0, 0, cairo))

    @Test fun midnightIsTwelveNotZero() {
        assertEquals("12:30 ص", at(0, 30))
    }

    @Test fun morningKeepsTheTicketClock() {
        assertEquals("7:38 ص", at(7, 38))
    }

    @Test fun noonIsTwelveAndAfterNoonCarriesTheMarker() {
        assertEquals("12:00 م", at(12, 0))
        assertEquals("9:55 م", at(21, 55))
    }

    @Test fun isoStampsAreReadInCairo() {
        // 00:30 in Cairo on 21 December is 22:30 UTC on 20 December: the offset must not move the hour.
        assertEquals("12:30 ص", TrainClock.of("2026-12-20T22:30:00.000Z"))
        assertEquals("7:38 ص", TrainClock.of("2026-12-21T07:38:00.000+02:00"))
    }

    @Test fun anUnreadableStampIsADashNotAGuess() {
        assertEquals("—", TrainClock.of("not a time"))
    }
}
