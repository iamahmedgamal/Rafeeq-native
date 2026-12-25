package eg.rafeeq.app.transit.unified

import java.time.Duration
import java.time.Instant

/** Unified searches aren't feeds; commercial answers cease to be recent even if the screen stays open.
 * Keep the timestamped schedule as last read, but do not rank or display stale price/seat inventory as current.
 */
object UnifiedCommercialFreshness {
    const val MAX_AGE_SECONDS = 120L

    fun isCurrent(row: UnifiedDeparture, now: Instant): Boolean {
        val readAt = row.readAt ?: return false
        if (row.origin != DepartureOrigin.LIVE || readAt.isAfter(now)) return false
        return Duration.between(readAt, now) < Duration.ofSeconds(MAX_AGE_SECONDS)
    }

    /** Only current operator evidence counts; timetable, expired and unknown seats are excluded. */
    fun isConfirmedAvailable(row: UnifiedDeparture, now: Instant): Boolean =
        isCurrent(row, now) && when (val seats = row.seats) {
            is UnifiedSeats.Count -> seats.remaining > 0
            UnifiedSeats.AvailableWithoutCount -> true
            else -> false
        }

    fun forDisplay(row: UnifiedDeparture, now: Instant): UnifiedDeparture =
        if (row.origin == DepartureOrigin.TIMETABLE || isCurrent(row, now)) row
        else row.copy(
            fareEgp = null,
            fareIsStartingPrice = false,
            seats = UnifiedSeats.Unknown,
            booking = row.booking.copy(kind = UnifiedBooking.Kind.CHECK_OFFICIAL),
        )
}
