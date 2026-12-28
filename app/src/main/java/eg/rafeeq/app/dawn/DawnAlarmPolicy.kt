package eg.rafeeq.app.dawn

/**
 * The one rule the alarm makes about time, pulled out of the receiver so it can be tested without a phone.
 *
 * An alarm that fires late — a Doze-batched inexact alarm, a phone that was off, a reboot gap — must not put the
 * Fajr screen in front of someone at 9am for a 5am prayer. A late alarm surfaces nothing; the same rule
 * [eg.rafeeq.app.notif.AdhanScheduler.GRACE_MILLIS] applies to the adhan.
 */
object DawnAlarmPolicy {

    /** How late is too late: the adhan's own window, so one app does not hold two ideas of "late". */
    const val GRACE_MILLIS = 15 * 60 * 1000L

    /**
     * True when this fire should surface the screen. A missing scheduled instant (0) is not treated as late: an
     * intent that lost its extra still rings, because a silent morning is the failure this feature exists to fix.
     */
    fun shouldSurface(scheduledAt: Long, nowMillis: Long, graceMillis: Long = GRACE_MILLIS): Boolean =
        scheduledAt <= 0L || nowMillis - scheduledAt <= graceMillis
}
