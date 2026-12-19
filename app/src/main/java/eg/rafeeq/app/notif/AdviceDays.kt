package eg.rafeeq.app.notif

import java.time.DayOfWeek
import java.time.ZonedDateTime

/**
 * Which real weekday each advice template fires on.
 *
 * The legacy numbers are Capacitor's: 0 = every day, 1 = Sunday ... 7 = Saturday. They are kept exactly as the app
 * shipped them, because the fasting reminders are deliberately sent the EVENING BEFORE the fast so people can
 * prepare suhoor. The legacy texts say so:
 *   fasting_mon (1 = Sunday, 20:30) - "🌿 تذكير بصيام غدٍ الاثنين" / "غداً الاثنين يوم تُعرض فيه الأعمال على الله…"
 *   fasting_thu (4 = Wednesday, 20:30) - "🌿 تذكير بصيام غدٍ الخميس" / "غداً الخميس سنة نبوية مباركة في الصيام…"
 *   friday_kahf and friday_salawat (6 = Friday) - Friday itself, as the texts say ("جمعة مباركة", "ساعة استجابة يوم الجمعة").
 *
 * Ahmed's correction (2026-12-05): the Sunday and Wednesday evenings are intentional, not a mis-fire. This object
 * therefore only translates the legacy number into a real weekday; it does not move any template to another day.
 * A template id the app does not know keeps its legacy number, translated the same way.
 */
object AdviceDays {
    /** The weekday numbers exactly as the legacy DEFAULT_SMART_TEMPLATES carry them (Capacitor: 0 daily, 1 Sunday ... 7 Saturday). */
    val LEGACY = mapOf(
        "adhkar_morning" to 0, "adhkar_evening" to 0, "adhkar_sleep" to 0,
        "fasting_mon" to 1, "fasting_thu" to 4,
        "friday_kahf" to 6, "friday_salawat" to 6,
        "services_tip" to 0,
        // family_daily_tip was dropped with «بيتك» (Ahmed, 13 Dec): no template carries that id any more, so the
        // weekday lookup was a number for a notification nothing can send.
    )

    fun legacyWeekday(id: String): Int? = LEGACY[id]

    /** Capacitor's weekday to ISO: 0 stays daily, 1 (Sunday) becomes 7, 2..7 shift down by one. */
    fun isoFromLegacy(n: Int): Int = when (n) {
        0 -> 0
        1 -> 7
        in 2..7 -> n - 1
        else -> 0
    }

    /**
     * The ISO day a template fires on. An empty id is the repeat-after-fire path, which already carries an ISO day.
     */
    fun isoDay(tpl: AdviceTemplate): Int =
        if (tpl.id.isEmpty()) (if (tpl.weekday in 1..7) tpl.weekday else 0)
        else isoFromLegacy(LEGACY[tpl.id] ?: tpl.weekday)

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
