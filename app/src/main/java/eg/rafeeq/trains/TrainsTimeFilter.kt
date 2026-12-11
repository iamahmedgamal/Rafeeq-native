package eg.rafeeq.trains

import java.time.OffsetDateTime

/**
 * Departure-time filter for the trains board (Ahmed 2026-12-11: date calendar
 * AND time selection). Pure logic, no Compose, so it is unit-testable.
 *
 * The filter is "departing at or after HH:mm" in Cairo wall-clock on the
 * travel date. It never hides a train silently: the screen states the active
 * filter and offers one tap to clear it. A train whose departure cannot be
 * parsed is KEPT — an unreadable time is not evidence the train leaves
 * earlier, and dropping it would hide a real train.
 */

/** Cairo minutes-of-day for an ENR ISO departure, or null when unparseable. */
fun departMinutesOfDay(departIso: String): Int? = runCatching {
    val t = OffsetDateTime.parse(departIso).atZoneSameInstant(CAIRO_ZONE)
    t.hour * 60 + t.minute
}.getOrNull()

/** Trains departing at/after [afterMinutes] (Cairo). Null filter = all trains. */
fun filterByDepartAfter(trains: List<Train>, afterMinutes: Int?): List<Train> {
    if (afterMinutes == null) return trains
    return trains.filter { train ->
        val dep = departMinutesOfDay(train.departIso)
        dep == null || dep >= afterMinutes
    }
}

/** Minutes-of-day → "HH:mm" (Western digits, as every time in the app). */
fun formatMinutesOfDay(minutes: Int): String =
    "%02d:%02d".format(minutes / 60, minutes % 60)
