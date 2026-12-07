package eg.rafeeq.app.worship

import java.time.LocalDate
import java.time.YearMonth

/**
 * The months a calendar request covers.
 *
 * The web asks for the month of the given date and the month after it (src/utils/prayerCalendar.js), and
 * [eg.rafeeq.app.worship.ui.HttpPrayerTimesSource.month] does the same, so the pair is decided by the month the screen
 * hands it. The screen handed `today.monthValue - 1`, which put the app a month behind the web: on 7 December it asked
 * for November and December while the web asked for December and January, and on the last day of a month it held no
 * days at all for the month about to start.
 */
object PrayerMonthWindow {
    /** The month a request starts at: the one today falls in. */
    fun start(today: LocalDate): YearMonth = YearMonth.of(today.year, today.monthValue)

    /** The months a request covers, in the order they are asked for. */
    fun months(today: LocalDate): List<YearMonth> = start(today).let { listOf(it, it.plusMonths(1)) }
}
