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

    /**
     * Only current operator evidence counts; timetable, expired and unknown seats are excluded.
     *
     * The seat question itself is answered by [eg.rafeeq.app.transit.SeatAvailabilityRule] and nowhere else
     * (review, 25 Dec): this function only adds the freshness half. A count that the source did not publish is
     * unknown here too, exactly as it is on the live bus board - the same trip cannot be «متاح» on one screen
     * and not on the other.
     */
    fun isConfirmedAvailable(row: UnifiedDeparture, now: Instant): Boolean {
        if (!isCurrent(row, now)) return false
        return when (val seats = row.seats) {
            is UnifiedSeats.Count -> eg.rafeeq.app.transit.SeatAvailabilityRule.confirmed(seats.remaining)
            else -> false
        }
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
