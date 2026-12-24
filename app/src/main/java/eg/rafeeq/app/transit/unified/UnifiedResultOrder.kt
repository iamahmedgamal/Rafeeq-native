package eg.rafeeq.app.transit.unified

/**
 * The one ordering and the one departure-time filter the unified results list uses (main, 24 Dec).
 *
 * It replaces the copy that lived in `UnifiedDepartures.kt`. That composable was never called - its only reference
 * was its own test - and a second comparator nobody runs is a trap for whoever comes next. The rules are the ones
 * that copy used, moved here where a boundary test can reach them without building a whole screen:
 *
 *  - a row whose departure is unknown is never dropped by the time filter, and it sorts last;
 *  - fastest is the duration, cheapest is the fare, nearest is the departure clock;
 *  - ties fall back to the departure clock and then to the operator, so the list does not reshuffle between two
 *    refreshes that returned the same trips.
 *
 * The accessors are passed in rather than read off a type, so the rule stays a rule: the screen hands it the four
 * numbers it already has, and the test hands it a row of three fields.
 */
object UnifiedResultOrder {

    enum class Mode { Fastest, Cheapest, Nearest }

    /** What the order needs from a row. Null means unknown, never zero: a missing fare is not a free trip. */
    data class Keys<T>(
        val minutesOfDay: (T) -> Int?,
        val durationMinutes: (T) -> Int?,
        val fare: (T) -> Double?,
        val operator: (T) -> String,
    )

    fun <T> apply(rows: List<T>, after: Int?, mode: Mode, keys: Keys<T>): List<T> {
        val kept = if (after == null) rows else rows.filter {
            val minute = keys.minutesOfDay(it)
            minute == null || minute >= after
        }
        return kept.sortedWith(
            compareBy<T> { primary(it, mode, keys) }
                .thenBy { keys.minutesOfDay(it) ?: Int.MAX_VALUE }
                .thenBy { keys.operator(it) },
        )
    }

    private fun <T> primary(row: T, mode: Mode, keys: Keys<T>): Double = when (mode) {
        Mode.Fastest -> keys.durationMinutes(row)?.toDouble() ?: Double.MAX_VALUE
        Mode.Cheapest -> keys.fare(row) ?: Double.MAX_VALUE
        Mode.Nearest -> keys.minutesOfDay(row)?.toDouble() ?: Double.MAX_VALUE
    }

    /** «٦:٠٠ م» for a minute of the day, the same shape the intercity board prints. */
    fun clockLabel(minuteOfDay: Int): String {
        val hour24 = (minuteOfDay / 60) % 24
        val minute = minuteOfDay % 60
        val suffix = if (hour24 < 12) "ص" else "م"
        val hour12 = when (val h = hour24 % 12) { 0 -> 12; else -> h }
        return "$hour12:${minute.toString().padStart(2, '0')} $suffix"
    }
}
