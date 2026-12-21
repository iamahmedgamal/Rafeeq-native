package eg.rafeeq.trains

import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.ZoneId

/**
 * The clock a person reads on a ticket, not the 24-hour one (Muse, 19 Dec, on the compact transit mock):
 * «12:30 ص» / «7:38 ص» / «9:55 م». The Arabic marker is the app's own — ص before noon, م after it.
 *
 * It lives here, not inside the screen, because the screen had two clocks: the bookable cards printed the ticket
 * clock while the timetable rows printed 24-hour times, so the same screen showed «9:55 م» and «00:30» for the same
 * kind of value (21 December, Ahmed's screenshots). One function, one format, and a test that pins it.
 */
object TrainClock {
    val CAIRO: ZoneId = ZoneId.of("Africa/Cairo")

    fun of(time: ZonedDateTime): String {
        val hour12 = if (time.hour % 12 == 0) 12 else time.hour % 12
        return "%d:%02d %s".format(hour12, time.minute, if (time.hour < 12) "ص" else "م")
    }

    /** An ISO stamp with an offset, read in Cairo wall-clock. «—» when the value cannot be parsed. */
    fun of(iso: String): String = runCatching {
        of(OffsetDateTime.parse(iso).atZoneSameInstant(CAIRO))
    }.getOrDefault("—")
}
