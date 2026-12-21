package eg.rafeeq.trains

import java.time.OffsetDateTime
import java.util.Locale
import java.time.ZonedDateTime
import java.time.ZoneId

/**
 * The clock a person reads on a ticket, not the 24-hour one (Muse, 19 Dec, on the compact transit mock):
 * «12:30 ص» / «7:38 ص» / «9:55 م». The Arabic marker is the app's own — ص before noon, م after it — and the
 * English interface reads AM/PM instead of carrying Arabic letters into a Latin screen (review, 21 Dec:
 * TrainClock built «ص»/«م» with no language at all, so every card said «9:55 م» in English too).
 *
 * It lives here, not inside the screen, because the screen had two clocks: the bookable cards printed the ticket
 * clock while the timetable rows printed 24-hour times, so the same screen showed «9:55 م» and «00:30» for the same
 * kind of value (21 December, Ahmed's screenshots). One function, one format, and a test that pins it in both
 * languages.
 */
object TrainClock {
    val CAIRO: ZoneId = ZoneId.of("Africa/Cairo")

    fun of(time: ZonedDateTime, english: Boolean = false): String {
        val hour12 = if (time.hour % 12 == 0) 12 else time.hour % 12
        val marker = when {
            time.hour < 12 -> if (english) "AM" else "ص"
            else -> if (english) "PM" else "م"
        }
        // Locale.US, not the phone's: under an Arabic device locale the formatter writes ٩:٥٥ and the screen would
        // break Ahmed's rule that every digit in the app is Western (review, 21 Dec, on the same line as the marker).
        return String.format(Locale.US, "%d:%02d %s", hour12, time.minute, marker)
    }

    /** An ISO stamp with an offset, read in Cairo wall-clock. «—» when the value cannot be parsed. */
    fun of(iso: String, english: Boolean = false): String = runCatching {
        of(OffsetDateTime.parse(iso).atZoneSameInstant(CAIRO), english)
    }.getOrDefault("—")
}
