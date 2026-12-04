package eg.rafeeq.app.notif

import java.time.DayOfWeek
import java.time.ZonedDateTime

/**
 * Which real weekday each advice template fires on. ISO numbering: 1 = Monday ... 7 = Sunday, 0 = every day.
 *
 * The legacy numbers were handed to Capacitor unchanged, where weekday 1 is Sunday, so the Monday template (1)
 * fired on Sunday and the Thursday one (4) on Wednesday. Ahmed's decision (2026-12-05): use the day each label
 * promises. Friday's two templates carry 6, which is Friday under Capacitor's numbering, and that is the day kept.
 * A template with no entry keeps its own number read as an ISO day.
 */
object AdviceDays {
    val BY_ID = mapOf(
        "adhkar_morning" to 0, "adhkar_evening" to 0, "adhkar_sleep" to 0,
        "fasting_mon" to 1, "fasting_thu" to 4,
        "friday_kahf" to 5, "friday_salawat" to 5,
        "services_tip" to 0, "family_daily_tip" to 0,
    )

    fun isoDay(tpl: AdviceTemplate): Int = BY_ID[tpl.id] ?: if (tpl.weekday in 1..7) tpl.weekday else 0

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
