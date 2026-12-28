package eg.rafeeq.app.product

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil

/**
 * Savings-goal arithmetic, all from the numbers the user entered: no network, no estimate presented as a fact.
 * [saved] and [target] are in pounds; [monthly] is what the user says they can put aside each month.
 */
object SavingsPlan {
    /**
     * [remaining] is null when the input is not a number at all - a projection that cannot be made is not a
     * projection of zero, and a screen reading zero would tell the person their goal is already met (main, 28 Dec).
     */
    data class Projection(val remaining: Double?, val monthsToGo: Int?, val arrival: LocalDate?, val reached: Boolean)

    fun projection(target: Double, saved: Double, monthly: Double, today: LocalDate): Projection {
        // NaN or an infinity is not a plan. Without this, NaN flowed through ceil(...).toInt() as 0 months and the
        // screen said the goal was reached today.
        if (!target.isFinite() || !saved.isFinite() || !monthly.isFinite()) return Projection(null, null, null, false)
        val remaining = (target - saved).coerceAtLeast(0.0)
        if (remaining == 0.0) return Projection(0.0, 0, today, true)
        if (monthly <= 0.0) return Projection(remaining, null, null, false)
        val months = ceil(remaining / monthly).toInt()
        return Projection(remaining, months, today.plusMonths(months.toLong()), false)
    }

    /** The monthly amount needed to arrive on [deadline]; null when there is nothing left or the date has passed. */
    fun neededPerMonth(target: Double, saved: Double, deadline: LocalDate, today: LocalDate): Double? {
        if (!target.isFinite() || !saved.isFinite()) return null
        val remaining = target - saved
        if (remaining <= 0.0) return null
        val months = ChronoUnit.MONTHS.between(today.withDayOfMonth(1), deadline.withDayOfMonth(1)).coerceAtLeast(1)
        if (!deadline.isAfter(today)) return null
        return remaining / months
    }

    /**
     * How many months sooner an extra one-off [extra] brings the goal, against the plan as it stands.
     *
     * A negative [extra] is a withdrawal, and the answer is negative with it: it costs months instead of saving
     * them, so nothing here can report a withdrawal as a saving. A number that is not a number has no answer.
     */
    fun monthsSavedByExtra(target: Double, saved: Double, monthly: Double, extra: Double, today: LocalDate): Int? {
        if (!extra.isFinite()) return null
        val base = projection(target, saved, monthly, today).monthsToGo ?: return null
        val with = projection(target, saved + extra, monthly, today).monthsToGo ?: return null
        return base - with
    }
}
