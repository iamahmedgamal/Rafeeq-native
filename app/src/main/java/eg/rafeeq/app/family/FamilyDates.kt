package eg.rafeeq.app.family

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.ceil

/** utils/familyDates.js. */
object FamilyDates {

    /** Adds whole months without day overflow: 31 Jan + 1 month is 28/29 Feb, never 3 Mar. */
    fun addMonthsClamped(date: LocalDate, months: Int): LocalDate {
        val first = date.withDayOfMonth(1).plusMonths(months.toLong())
        val last = first.lengthOfMonth()
        return first.withDayOfMonth(minOf(date.dayOfMonth, last))
    }

    /**
     * Next vaccine stage for the home card. Upcoming stages come first; a missed stage is never hidden
     * or shown as "today". [isIncomplete] decides whether a stage still has a missing mandatory row.
     */
    fun nextVaccineStage(
        stages: List<VaccineStage>,
        birthDate: String,
        isIncomplete: (VaccineStage) -> Boolean,
        now: Instant,
        zone: ZoneId = ZoneId.systemDefault()
    ): NextStage? {
        if (birthDate.isBlank()) return null
        val birth = runCatching { LocalDate.parse(birthDate) }.getOrNull() ?: return null
        var overdue: Pair<VaccineStage, Int>? = null
        for (stage in stages) {
            if (!isIncomplete(stage)) continue
            val due = addMonthsClamped(birth, stage.months)
            val dueAt = due.atStartOfDay(zone).toInstant()
            val diff = ceil((dueAt.toEpochMilli() - now.toEpochMilli()) / 86_400_000.0).toInt()
            if (diff >= 0) {
                return NextStage(stage, diff, false, overdue?.second ?: 0, overdue?.first)
            }
            overdue = stage to -diff
        }
        val missed = overdue ?: return null
        return NextStage(missed.first, missed.second, true, missed.second, missed.first)
    }

    fun atLocal(date: LocalDate, time: LocalTime, zone: ZoneId): Instant =
        ZonedDateTime.of(date, time, zone).toInstant()
}
