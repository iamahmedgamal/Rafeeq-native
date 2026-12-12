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

    fun atLocal(date: LocalDate, time: LocalTime, zone: ZoneId): Instant =
        ZonedDateTime.of(date, time, zone).toInstant()
}
