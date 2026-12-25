package eg.rafeeq.trains

import java.time.Instant

/** Manual checks, the board and the map have one 120-second freshness rule. Historical readings may retain
 * their explicit time, but never claim to be live or turn an absent reading into zero. */
object SeatReading {
    const val STALE_AFTER_MINUTES: Long = 2
    fun isStale(readAt: Instant, now: Instant): Boolean = !bookingSeatsFresh(readAt, now)
}
