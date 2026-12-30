package eg.rafeeq.app.transit.unified

/**
 * Train against bus for the trip that was searched (approved by Ahmed, 30 Dec 2026). Each line is read off the rows
 * the list already shows: the lowest announced fare and the shortest announced duration per mode. Nothing is
 * estimated; an unknown stays null.
 */
object UnifiedModeCompare {

    data class Line(val mode: UnifiedMode, val trips: Int, val fromFare: Double?, val shortestMinutes: Int?)

    /** Empty unless both modes have trips: one mode alone is not a comparison. */
    fun of(rows: List<UnifiedDeparture>): List<Line> {
        val lines = UnifiedMode.values().mapNotNull { mode ->
            val own = rows.filter { it.mode == mode }
            if (own.isEmpty()) null else Line(
                mode = mode,
                trips = own.size,
                fromFare = own.mapNotNull { it.fareEgp }.filter { it.isFinite() && it > 0 }.minOrNull(),
                shortestMinutes = own.mapNotNull { it.durationMinutes }.filter { it > 0 }.minOrNull(),
            )
        }
        return if (lines.size < 2) emptyList() else lines
    }
}
