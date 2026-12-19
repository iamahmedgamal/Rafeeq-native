package eg.rafeeq.app.worship

import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoUnit

/**
 * «فاضل كام يوم على رمضان» — Ahmed, 2026-12-18: a quiet reminder on the
 * prayer card and the prayer widgets, appearing on its own in the run-up
 * to Ramadan every year and disappearing once the month begins.
 *
 * The count is never invented: when Dar al-Ifta has announced the start
 * (HijriEgypt rows, bundled or published), the announced date decides —
 * including staying hidden while it is still more than [WINDOW_DAYS] away.
 * Only with no announced row at all does the calculated Hijri calendar
 * (Umm al-Qura, the same fallback the app already shows for the Hijri
 * date) estimate the run-up, so the reminder still returns every year
 * before any announcement lands; the announced row then corrects it.
 */
object RamadanCountdown {
    const val WINDOW_DAYS = 60

    /** Days until 1 Ramadan when within the window; null in Ramadan or too far out. */
    fun daysUntil(
        today: LocalDate,
        starts: List<HijriEgypt.Start> = HijriEgypt.mergedStarts(),
    ): Int? {
        val ramadans = starts.filter { it.hm == 9 }
            .mapNotNull { runCatching { LocalDate.parse(it.start) }.getOrNull() }
            .sorted()
        // Inside an announced Ramadan (until Shawwal's announced start, or
        // 30 days when that row is not known yet): no countdown.
        for (start in ramadans) {
            if (today.isBefore(start)) {
                val diff = ChronoUnit.DAYS.between(today, start).toInt()
                return diff.takeIf { it in 1..WINDOW_DAYS }
            }
            val shawwal = starts.firstOrNull { it.hm == 10 && it.start > start.toString() }
                ?.let { runCatching { LocalDate.parse(it.start) }.getOrNull() }
            val end = shawwal ?: start.plusDays(30)
            if (today.isBefore(end)) return null
        }
        if (ramadans.any { it.isAfter(today) }) return null // announced, just far away
        // No announced row settles it: calculated Hijri estimate.
        val hijri = runCatching { HijrahDate.from(today) }.getOrNull() ?: return null
        val month = hijri.get(java.time.temporal.ChronoField.MONTH_OF_YEAR)
        if (month == 9) return null
        val year = hijri.get(java.time.temporal.ChronoField.YEAR)
        val target = runCatching {
            HijrahDate.of(if (month < 9) year else year + 1, 9, 1)
        }.getOrNull() ?: return null
        val diff = (target.toEpochDay() - today.toEpochDay()).toInt()
        return diff.takeIf { it in 1..WINDOW_DAYS }
    }

    fun label(days: Int, english: Boolean): String = if (english) {
        if (days == 1) "1 day until Ramadan" else "$days days until Ramadan"
    } else when (days) {
        1 -> "فاضل يوم على رمضان"
        2 -> "فاضل يومين على رمضان"
        in 3..10 -> "فاضل $days أيام على رمضان"
        else -> "فاضل $days يوم على رمضان"
    }

    /** Today's label, or null when the reminder stays hidden. */
    fun labelFor(today: LocalDate, english: Boolean): String? =
        daysUntil(today)?.let { label(it, english) }
}
