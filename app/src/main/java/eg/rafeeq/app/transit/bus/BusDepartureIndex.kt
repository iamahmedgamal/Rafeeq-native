package eg.rafeeq.app.transit.bus

/**
 * The bus board's departure index (Ahmed, 2026-12-20 data: one route carries up to 25 trips).
 *
 * Pure functions over the raw "yyyy-MM-ddTHH:mm:ss" strings, with no model and no Android on them, so the rule
 * is decided and unit-tested on its own — the board only asks which hours exist and which trips belong to one.
 * A row whose time cannot be read is never given an invented hour: it is counted apart so the screen can say so.
 */
object BusDepartureIndex {

    /** Wall-clock minutes of day, or null when [departAt] is missing or unreadable. */
    fun minutesOfDay(departAt: String?): Int? {
        if (departAt == null || departAt.length < 16) return null
        val hour = departAt.substring(11, 13).toIntOrNull() ?: return null
        val minute = departAt.substring(14, 16).toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour * 60 + minute
    }

    /** Hours that have trips, in departure order, each with how many leave in it. */
    fun hours(departAt: List<String?>): List<BusDepartureHour> =
        departAt.mapNotNull { minutesOfDay(it)?.div(60) }
            .groupingBy { it }.eachCount()
            .toSortedMap()
            .map { (hour, count) -> BusDepartureHour(hour, count) }

    /** An unavailable selection must never hide the only controls that could clear it. */
    fun visibleHour(requested: Int?, hours: List<BusDepartureHour>): Int? =
        requested?.takeIf { hours.size > 1 && hours.any { h -> h.hour == it } }

    /** One left-to-right isolation for the complete clock range; no ambiguous count or reversed number. */
    fun hourLabel(hour: Int): String {
        require(hour in 0..23)
        val h = hour.toString().padStart(2, '0')
        return "\u2066$h:00–$h:59\u2069"
    }

    /** Preserve published class spelling; only isolate Latin-only labels from surrounding RTL text. */
    fun isolateLatinLabel(label: String): String =
        if (label.any { it in 'A'..'Z' || it in 'a'..'z' } &&
            label.none { Character.getDirectionality(it) == Character.DIRECTIONALITY_RIGHT_TO_LEFT ||
                Character.getDirectionality(it) == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC })
            "\u2066$label\u2069" else label

    /** The positions of the trips that leave in [hour]; timeless rows never match an hour. */
    fun positionsInHour(departAt: List<String?>, hour: Int): List<Int> =
        departAt.indices.filter { minutesOfDay(departAt[it])?.div(60) == hour }

    /** How many rows the board cannot place on a clock at all. */
    fun timeless(departAt: List<String?>): Int = departAt.count { minutesOfDay(it) == null }
}

/** One entry of the board's departure index: the wall-clock hour and how many trips leave in it. */
data class BusDepartureHour(val hour: Int, val count: Int)
