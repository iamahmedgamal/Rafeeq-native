package eg.rafeeq.trains

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * One clock on the trains screen, in both languages. The bookable cards printed the ticket clock and the timetable
 * rows printed 24-hour times, so the same screen showed «9:55 م» next to «00:30» (21 December, Ahmed's screenshots).
 * These pin the format both now use, including the two shapes that made the split visible — and the marker itself:
 * the Arabic interface reads «ص»/«م» while the English one reads AM/PM (review, 21 Dec: the marker was built with no
 * language, so English screens carried Arabic letters).
 */
class TrainClockTest {
    private val cairo: ZoneId = ZoneId.of("Africa/Cairo")

    private fun at(hour: Int, minute: Int, english: Boolean = false): String =
        TrainClock.of(ZonedDateTime.of(2026, 12, 21, hour, minute, 0, 0, cairo), english)

    @Test fun midnightIsTwelveNotZero() {
        assertEquals("12:30 ص", at(0, 30))
        assertEquals("12:30 AM", at(0, 30, english = true))
    }

    @Test fun morningKeepsTheTicketClock() {
        assertEquals("7:38 ص", at(7, 38))
        assertEquals("7:38 AM", at(7, 38, english = true))
    }

    @Test fun noonIsTwelveAndAfterNoonCarriesTheMarker() {
        assertEquals("12:00 م", at(12, 0))
        assertEquals("9:55 م", at(21, 55))
        assertEquals("12:00 PM", at(12, 0, english = true))
        assertEquals("9:55 PM", at(21, 55, english = true))
    }

    @Test fun theEnglishInterfaceCarriesNoArabicLetters() {
        for (hour in 0..23) {
            val shown = at(hour, 5, english = true)
            assertEquals("hour $hour leaked Arabic", false, shown.any { it in 'ء'..'ي' })
        }
    }

    @Test fun isoStampsAreReadInCairo() {
        // 00:30 in Cairo on 21 December is 22:30 UTC on 20 December: the offset must not move the hour.
        assertEquals("12:30 ص", TrainClock.of("2026-12-20T22:30:00.000Z"))
        assertEquals("7:38 ص", TrainClock.of("2026-12-21T07:38:00.000+02:00"))
        assertEquals("12:30 AM", TrainClock.of("2026-12-20T22:30:00.000Z", english = true))
        assertEquals("7:38 AM", TrainClock.of("2026-12-21T07:38:00.000+02:00", english = true))
    }

    @Test fun anArabicPhoneLocaleStillPrintsWesternDigits() {
        // The formatter used to follow the device locale: on an Arabic phone the clock read «٩:٥٥ م». Ahmed's rule
        // is Western digits everywhere (6 Dec), so the format is pinned to Locale.US (review, 21 Dec).
        val before = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale("ar", "EG"))
            assertEquals("9:55 م", at(21, 55))
            assertEquals("12:30 AM", at(0, 30, english = true))
        } finally {
            java.util.Locale.setDefault(before)
        }
    }

    @Test fun anUnreadableStampIsADashNotAGuess() {
        assertEquals("—", TrainClock.of("not a time"))
        assertEquals("—", TrainClock.of("not a time", english = true))
    }
}
