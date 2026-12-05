package eg.rafeeq.app.family

/**
 * The rule the vitals form applies to a picked date and time. VitalsLog.jsx caps its datetime-local input at
 * now plus sixty seconds; here a time past that cap is refused with a message instead of being clamped, because
 * a reading silently moved to a different time is a wrong record that nobody notices.
 */
object VitalsTimes {
    const val MAX_AHEAD_MS = 60_000L

    fun isAllowed(selectedMs: Long, nowMs: Long): Boolean = selectedMs <= nowMs + MAX_AHEAD_MS

    /** The stored value: the picked time, or now when nothing was picked. */
    fun resolve(pickedMs: Long?, nowMs: Long): Long = pickedMs ?: nowMs
}
