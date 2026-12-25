package eg.rafeeq.app.notif

import java.time.DayOfWeek
import java.time.ZonedDateTime

/**
 * Which real weekday each advice template fires on.
 *
 * ONE numbering, ISO, everywhere (main, 25 Dec): 1 = Monday ... 7 = Sunday, and 0 = every day. `SmartTemplates` used
 * to carry Capacitor's numbers (0 = every day, 1 = Sunday ... 7 = Saturday) while `AdviceTemplates` and this file
 * worked in ISO, and a map in between translated one into the other. Two representations of the same fact meant a new
 * template written as `0` for «Sunday» silently became a daily one, so the map is gone and the templates are written
 * in the numbering the rest of the app reads.
 *
 * The days themselves are unchanged, because they are a product decision and not a numbering one (Ahmed, 2026-12-05):
 * the fasting reminders go out the EVENING BEFORE the fast so people can prepare suhoor -
 *   fasting_mon  (Sunday 20:30)    - "تذكير بصيام غدٍ الاثنين"
 *   fasting_thu  (Wednesday 20:30) - "تذكير بصيام غدٍ الخميس"
 * and the two Friday templates fire on Friday itself.
 */
object AdviceDays {

    /**
     * The ISO day a template fires on, or 0 for every day. An empty id is the repeat-after-fire path, which already
     * carries an ISO day, so both paths answer the same way.
     */
    fun isoDay(tpl: AdviceTemplate): Int = if (tpl.weekday in 1..7) tpl.weekday else 0

    /** Next time this template should fire, strictly after [now]. A template hour of 0 means 8, as in the legacy plan. */
    fun nextFire(tpl: AdviceTemplate, now: ZonedDateTime): ZonedDateTime {
        val hour = if (tpl.hour == 0) 8 else tpl.hour.coerceIn(0, 23)
        val minute = tpl.minute.coerceIn(0, 59)
        val day = isoDay(tpl)
        var candidate = now.withHour(hour).withMinute(minute).withSecond(0).withNano(0)
        if (!candidate.isAfter(now)) candidate = candidate.plusDays(1)
        if (day in 1..7) {
            val target = DayOfWeek.of(day)
            var guard = 0
            while (candidate.dayOfWeek != target && guard < 8) { candidate = candidate.plusDays(1); guard++ }
        }
        return candidate
    }
}
