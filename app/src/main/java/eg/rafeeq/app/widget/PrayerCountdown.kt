package eg.rafeeq.app.widget

/**
 * The one countdown source for widget, app and notifications.
 *
 * Ahmed's rules: no seconds anywhere, Western digits everywhere except Quran
 * text inside the Mushaf. The label is minute-granular and rounds up, so it
 * never claims less time than really remains. Pure logic, unit-tested.
 */
object PrayerCountdown {

    /** «بعد 1س 23د» / «بعد 45د» / «» when nothing remains. Western digits only. */
    fun label(millisRemaining: Long): String {
        if (millisRemaining <= 0L) return ""
        val totalMinutes = ((millisRemaining + 59_999L) / 60_000L).toInt()
        if (totalMinutes <= 0) return ""
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        val hoursPart = if (hours > 0) "${hours}س " else ""
        return "بعد $hoursPart${minutes}د"
    }

    /** Next wall-clock minute boundary strictly after [nowMillis], for widget refresh alarms. */
    fun nextMinuteBoundary(nowMillis: Long): Long =
        (nowMillis / 60_000L + 1L) * 60_000L + 500L
}
