package eg.rafeeq.app.widget
import eg.rafeeq.app.i18n.WorshipChrome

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
        val hoursPart = if (hours > 0) WorshipChrome.tr("{h} س ", mapOf("h" to (hours))) else ""
        return WorshipChrome.tr("بعد {hours}{minutes} د", mapOf("hours" to (hoursPart), "minutes" to (minutes)))
    }

    /** Compact numeric hero, same rounded-up minute truth as [label]. The next-prayer label supplies context.
     * Western digits, no leading zero on the hour: «1:18», never «01:18» and never Arabic-Indic (Ahmed's law). */
    fun numericLabel(millisRemaining: Long): String {
        if (millisRemaining <= 0L) return ""
        val minutes = (millisRemaining + 59_999L) / 60_000L
        return java.lang.String.format(java.util.Locale.US, "%d:%02d", minutes / 60, minutes % 60)
    }

    /** Next wall-clock minute boundary strictly after [nowMillis], for widget refresh alarms. */
    fun nextMinuteBoundary(nowMillis: Long): Long =
        (nowMillis / 60_000L + 1L) * 60_000L + 500L
}
