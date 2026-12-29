package eg.rafeeq.app.dawn

/**
 * The backup ring between Fajr and sunrise.
 *
 * Without it the Fajr alarm is one shot: it rings once, the person sleeps through it, and the morning is gone with
 * nothing said. Ahmed's sentence is «المنبه مايقفلش غير لما تثبت إنك قمت», and one ring cannot keep that promise - a
 * single missed sound is indistinguishable from an alarm that never had a ladder.
 *
 * The rule, and nothing beyond it: while the alarm is on, the morning is unproved and the sun has not risen, the next
 * ring is two minutes away. Once the ladder proves the morning the chain stops; once the sun is up it stops too - a
 * Fajr screen at 9am is worse than a quiet morning, the same rule the adhan already follows.
 *
 * The logic lives here, away from Android, because it runs inside a ringing alarm and because it has to be testable:
 * [DawnScheduler] arms it with `setAndAllowWhileIdle` (a plain repeating alarm is deferred in Doze and would not
 * ring at all), [DawnAlarmReceiver] asks this object whether to ring again.
 */
object DawnRing {

    /** Two minutes, as the spec says: long enough to be a second chance, short enough to still be the same morning. */
    const val STEP_MS = 2 * 60 * 1000L

    /**
     * When the next ring should be, or null when the chain is done.
     *
     * Null means all three of these: the alarm is off, the morning is already proved, or the next two-minute step
     * would land at or after sunrise.
     */
    fun nextRingAt(nowMillis: Long, sunriseMillis: Long, proved: Boolean, enabled: Boolean): Long? {
        if (!enabled || proved) return null
        val next = nowMillis + STEP_MS
        return if (next < sunriseMillis) next else null
    }

    /**
     * Whether a ring that just fired should put the screen up.
     *
     * A ring armed two minutes ago can land on a morning that has since been proved, or after sunrise on a phone that
     * slept through the window. Both are silent: nothing to prove, and nothing honest to say at 9am.
     */
    fun shouldRing(nowMillis: Long, sunriseMillis: Long, proved: Boolean, enabled: Boolean): Boolean =
        enabled && !proved && nowMillis < sunriseMillis
}
