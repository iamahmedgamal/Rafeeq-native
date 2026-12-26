package eg.rafeeq.app.transit

/** A recorded local bus/minibus path, not a real-time route or a timed connection.
 * Stops match exactly after Arabic normalization. No inferred walking, station aliases or reverse directions.
 */
object LocalLegPlanner {
    data class Leg(val row: JMap, val board: String, val alight: String)
    data class Option(val legs: List<Leg>) {
        val confirmed: Boolean get() = legs.all { it.row["currentOperationConfirmed"] == true }
    }

    private data class Route(val row: JMap, val stops: List<String>) {
        val keys = stops.map(Catalog::searchKey)
        fun uniqueIndex(key: String): Int = keys.indexOf(key).takeIf { i -> i >= 0 && keys.lastIndexOf(key) == i } ?: -1
    }

    private fun route(row: JMap): Route? {
        if (row["status"] == "closed" || row["status"] == "suspended") return null
        if (T.strOr(row["source"]).isBlank()) return null
        if (T.strOr(row["no"]).isBlank()) return null
        // Qualify the route using the catalog, not a free-text guess. Missing endpoints may be supplied only by
        // the record's explicitly directed from/to fields, and contradictory ordering is refused.
        val stops = PublicTransitLogic.routeStops(T.strOr(row["route"])).toMutableList()
        val from = T.strOr(row["from"]).trim()
        val to = T.strOr(row["to"]).trim()
        val f = Catalog.searchKey(from)
        val t = Catalog.searchKey(to)
        if (f.isNotBlank() && f == t) return null
        val keys = stops.map(Catalog::searchKey)
        val fromIdx = keys.indexOf(f)
        val toIdx = keys.indexOf(t)
        if (fromIdx >= 0 && toIdx >= 0 && fromIdx >= toIdx) return null
        if (from.isNotBlank() && fromIdx < 0) stops.add(0, from)
        if (to.isNotBlank() && toIdx < 0) stops.add(to)
        if (stops.size < 2) return null
        return Route(row, stops)
    }

    fun options(rows: List<JMap>, from: String, to: String, limit: Int = 8): List<Option> {
        if (limit <= 0) return emptyList()
        val a = Catalog.searchKey(from)
        val b = Catalog.searchKey(to)
        if (a.isBlank() || b.isBlank() || a == b) return emptyList()
        val routes = rows.mapNotNull(::route)
        val starts = routes.mapNotNull { r -> r.uniqueIndex(a).takeIf { it >= 0 }?.let { r to it } }
        val ends = routes.mapNotNull { r -> r.uniqueIndex(b).takeIf { it >= 0 }?.let { r to it } }
        val direct = starts.mapNotNull { (r, i) ->
            val j = r.uniqueIndex(b)
            if (j > i) Option(listOf(Leg(r.row, r.stops[i], r.stops[j]))) else null
        }
        // One change only, and only at an exact recorded common stop. Names alone don't prove distance or
        // that two platforms coincide, so the UI must display an explicit interchange/walk warning.
        val changes = sequence {
            for ((first, i) in starts) for ((last, j) in ends) {
                if (first === last || first.row["no"] == last.row["no"]) continue
                for (k in i + 1 until first.stops.size) {
                    val key = first.keys[k]
                    if (key == a || key == b || key.isBlank() || first.uniqueIndex(key) != k) continue
                    val n = last.uniqueIndex(key)
                    if (n < 0 || n >= j) continue
                    yield(Option(listOf(
                        Leg(first.row, first.stops[i], first.stops[k]), Leg(last.row, last.stops[n], last.stops[j]),
                    )))
                    // A common name is not a timed transfer: offer only one exact connection per pair.
                    break
                }
            }
        }
        return (direct.asSequence() + changes)
            .distinctBy { option -> option.legs.map { listOf(it.row["no"], it.board, it.alight) } }
            .sortedWith(compareBy<Option> { it.legs.size }.thenByDescending { it.confirmed }
                .thenBy { it.legs.joinToString("|") { leg -> T.strOr(leg.row["no"]) } })
            .take(limit).toList()
    }
}
