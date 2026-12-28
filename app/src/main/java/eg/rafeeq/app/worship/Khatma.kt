package eg.rafeeq.app.worship

import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * The khatma planner that lives inline in src/components/Worship.jsx: how many pages a day
 * for a 15/30/60 day khatma, the reading progress, and the streak of marked days.
 * The streak counts today when today is marked, otherwise it starts from yesterday, so a
 * person who has not marked today yet does not lose the run.
 */
object Khatma {
    const val TOTAL_PAGES = 604
    val PLANS = listOf(15, 30, 60)

    fun pagesPerDay(days: Int): Int = ceil(TOTAL_PAGES.toDouble() / days).toInt()
    fun pagesPerSalah(days: Int): Int = ceil(TOTAL_PAGES.toDouble() / days / 5.0).toInt()
    fun progressPercent(page: Int): Int = ((page.toDouble() / TOTAL_PAGES) * 100).roundToInt()

    fun streak(done: Set<String>, today: LocalDate): Int {
        var n = 0
        var day = if (today.toString() in done) today else today.minusDays(1)
        while (day.toString() in done) {
            n++
            day = day.minusDays(1)
        }
        return n
    }

    /** The legacy keeps only the newest 400 marked days. */
    fun trim(done: Set<String>): Set<String> = done.sorted().takeLast(400).toSet()

    /** A flexible plan: what is left of the mushaf spread over the days that are left (today included). */
    data class Rebalanced(val pagesLeft: Int, val daysLeft: Int, val perDay: Int, val perSalah: Int, val finished: Boolean)

    /**
     * A missed day does not end the plan: the pages still unread are redistributed over the remaining days up to
     * [endDate]. Pure arithmetic on the stored page and date; the screen offers it and the reader accepts it.
     * A past or same-day end date counts as one day, so the answer is always a number a person can read today.
     */
    fun rebalance(currentPage: Int, endDate: LocalDate, today: LocalDate): Rebalanced {
        val left = (TOTAL_PAGES - currentPage.coerceIn(0, TOTAL_PAGES)).coerceAtLeast(0)
        val days = (java.time.temporal.ChronoUnit.DAYS.between(today, endDate) + 1).toInt().coerceAtLeast(1)
        if (left == 0) return Rebalanced(0, days, 0, 0, true)
        val perDay = ceil(left.toDouble() / days).toInt()
        return Rebalanced(left, days, perDay, ceil(perDay / 5.0).toInt(), false)
    }
}
