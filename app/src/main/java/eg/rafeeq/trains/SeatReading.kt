package eg.rafeeq.trains

import java.time.Duration
import java.time.Instant

/**
 * How old a seat count is (main, 20 Dec).
 *
 * A seat count is a photograph of one moment, not a fact about the train. The
 * screen already prints the clock it was taken at; this says when that clock is
 * too old to read as "now". Thirty minutes is the line: past it the number is
 * still shown - it was true when ENR said it - but it stops presenting itself as
 * live, because a rider who plans around a half-hour-old count is planning
 * around a number nobody is keeping up to date.
 *
 * Nothing here turns a failed reading into a zero: an answer that never arrived
 * is [SeatAvailability.Unknown] and prints no count at all, which is a different
 * state from a real zero.
 */
object SeatReading {

    /** Past this, a reading says so instead of passing for live. */
    const val STALE_AFTER_MINUTES: Long = 30

    fun isStale(readAt: Instant, now: Instant): Boolean =
        Duration.between(readAt, now).toMinutes() > STALE_AFTER_MINUTES
}
