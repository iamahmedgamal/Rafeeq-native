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
    String.format(java.util.Locale.US, "%02d:%02d", minutes / 60, minutes % 60)

/**
 * How the board is ordered — the sort chip's three options (Muse, 20 Dec).
 *
 * NEAREST is the order the board arrives in and the one the tab opens on: soonest departure first. A train whose
 * departure cannot be parsed sorts last rather than first; a train with no fare sorts last under CHEAPEST for the
 * same reason - an unknown number is not evidence of a small one.
 */
enum class TrainSort { NEAREST, FASTEST, CHEAPEST }

fun classesForFilter(classes: List<TrainClassAvailability>, selectedClass: String): List<TrainClassAvailability> =
    if (selectedClass.isEmpty()) classes else classes.filter { it.code == selectedClass }

fun matchesClassAndAvailability(
    classes: List<TrainClassAvailability>, selectedClass: String, availableOnly: Boolean,
    availabilityKnown: Boolean = true,
): Boolean {
    val matching = classesForFilter(classes, selectedClass)
    if (selectedClass.isNotEmpty() && matching.isEmpty()) return false
    return !availableOnly || (availabilityKnown && matching.any { it.availability() == ClassAvailability.AVAILABLE })
}

fun showTimetableRows(selectedClass: String, availableOnly: Boolean): Boolean =
    selectedClass.isEmpty() && !availableOnly

fun lowestFareForFilter(classes: List<TrainClassAvailability>, selectedClass: String): Double? =
    classesForFilter(classes, selectedClass).mapNotNull { it.fareEgp }.minOrNull()

fun sortTrains(trains: List<Train>, sort: TrainSort, selectedClass: String = ""): List<Train> = when (sort) {
    TrainSort.NEAREST -> trains.sortedBy { departMinutesOfDay(it.departIso) ?: Int.MAX_VALUE }
    TrainSort.FASTEST -> trains.sortedBy { it.durationMin }
    TrainSort.CHEAPEST -> trains.sortedBy { t -> lowestFareForFilter(t.classes, selectedClass) ?: Double.MAX_VALUE }
}

/**
 * A part of the day in Cairo wall clock, with the edges Muse fixed on 20 Dec: فجرًا 4–7, صباحًا 7–12,
 * بعد الظهر 12–17, مساءً 17–24. [toMinutes] is exclusive, so a 07:00 departure is morning and not dawn, and
 * 24:00 closes the evening rather than rolling into tomorrow.
 */
data class DayPart(val key: String, val labelAr: String, val fromMinutes: Int, val toMinutes: Int)

val DAY_PARTS = listOf(
    DayPart("fajr", "فجرًا", 4 * 60, 7 * 60),
    DayPart("morning", "صباحًا", 7 * 60, 12 * 60),
    DayPart("afternoon", "بعد الظهر", 12 * 60, 17 * 60),
    DayPart("evening", "مساءً", 17 * 60, 24 * 60),
)

/** Trains departing inside [part]; null keeps the whole board. An unreadable time is kept, as above. */
fun filterByDayPart(trains: List<Train>, part: DayPart?): List<Train> {
    if (part == null) return trains
    return trains.filter { train ->
        val dep = departMinutesOfDay(train.departIso) ?: return@filter true
        dep >= part.fromMinutes && dep < part.toMinutes
    }
}
