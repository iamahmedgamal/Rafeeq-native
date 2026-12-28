package eg.rafeeq.app.product

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil

/**
 * Savings-goal arithmetic, all from the numbers the user entered: no network, no estimate presented as a fact.
 * [saved] and [target] are in pounds; [monthly] is what the user says they can put aside each month.
 */
object SavingsPlan {
    data class Projection(val remaining: Double, val monthsToGo: Int?, val arrival: LocalDate?, val reached: Boolean)

    fun projection(target: Double, saved: Double, monthly: Double, today: LocalDate): Projection {
        val remaining = (target - saved).coerceAtLeast(0.0)
        if (remaining == 0.0) return Projection(0.0, 0, today, true)
        if (monthly <= 0.0) return Projection(remaining, null, null, false)
        val months = ceil(remaining / monthly).toInt()
        return Projection(remaining, months, today.plusMonths(months.toLong()), false)
    }

    /** The monthly amount needed to arrive on [deadline]; null when there is nothing left or the date has passed. */
    fun neededPerMonth(target: Double, saved: Double, deadline: LocalDate, today: LocalDate): Double? {
        val remaining = target - saved
        if (remaining <= 0.0) return null
        val months = ChronoUnit.MONTHS.between(today.withDayOfMonth(1), deadline.withDayOfMonth(1)).coerceAtLeast(1)
        if (!deadline.isAfter(today)) return null
        return remaining / months
    }

    /** How many months sooner an extra one-off [extra] brings the goal, against the plan as it stands. */
    fun monthsSavedByExtra(target: Double, saved: Double, monthly: Double, extra: Double, today: LocalDate): Int? {
        val base = projection(target, saved, monthly, today).monthsToGo ?: return null
        val with = projection(target, saved + extra, monthly, today).monthsToGo ?: return null
        return base - with
    }
}
