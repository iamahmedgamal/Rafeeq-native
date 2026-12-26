package eg.rafeeq.app.transit.journey

import java.time.LocalDate
import java.util.PriorityQueue
import kotlin.math.*

/** Source-recorded stop IDs and ordered one-way route patterns, never name-level intersections. */
data class JourneyStop(val id: String, val ar: String, val en: String, val lat: Double, val lon: Double) {
    val name: String get() = ar.ifBlank { en }
}

data class JourneyPattern(
    val id: String, val routeId: String, val agency: String, val ar: String, val en: String,
    val shortName: String, val weekdayMask: Int, val stopIds: List<String>,
    /** Published flat route tariff only where supported by the product's source policy. */
    val fareEgp: Double?,
    /** Source template cumulative ride-time offsets. Not a timed service or a guaranteed arrival. */
    val durationMinutes: List<Double>? = null,
) {
    val title get() = listOf(shortName, ar.ifBlank { en }).filter { it.isNotBlank() }.distinct().joinToString(" · ")
    fun runsOn(date: LocalDate): Boolean = weekdayMask and (1 shl (date.dayOfWeek.value - 1)) != 0
}

data class JourneyLeg(
    val pattern: JourneyPattern, val board: JourneyStop, val alight: JourneyStop, val rideMinutes: Double?,
)

data class LocalJourney(val legs: List<JourneyLeg>) {
    val boardings: Int get() = legs.size
    val fareEgp: Double? = if (legs.all { it.pattern.fareEgp != null }) legs.sumOf { it.pattern.fareEgp!! } else null
    val rideMinutes: Double? = if (legs.all { it.rideMinutes != null }) legs.sumOf { it.rideMinutes!! } else null
}

data class NearbyStop(val stop: JourneyStop, val straightLineMetres: Int)

/** Bounds are explicit; this is an offline best-effort graph search, not a complete multimodal timetable. */
class JourneyGraph(
    val stops: Map<String, JourneyStop>, patterns: List<JourneyPattern>,
    val validFrom: LocalDate, val validUntil: LocalDate,
) {
    enum class Order { FEWEST_CHANGES, CHEAPEST, RIDE_TIME, BALANCED }

    private data class Boarding(val pattern: JourneyPattern, val index: Int)
    private val boardings: Map<String, List<Boarding>> = buildMap<String, MutableList<Boarding>> {
        patterns.asSequence().filter { p ->
            p.stopIds.size >= 2 && p.stopIds.all { it in stops }
        }.forEach { p ->
            // Repeated stop IDs can represent a loop. Keep each position separately, never reverse the sequence.
            for (i in 0 until p.stopIds.lastIndex) getOrPut(p.stopIds[i]) { mutableListOf() }.add(Boarding(p, i))
        }
    }.mapValues { (_, values) -> values.sortedWith(compareBy({ it.pattern.id }, { it.index })) }

    fun validOn(date: LocalDate) = !date.isBefore(validFrom) && !date.isAfter(validUntil)

    /** Published stop and terminal coordinates, not a walkable transfer or station entrance. */
    fun nearby(lat: Double?, lon: Double?, maxMetres: Int = 350, limit: Int = 8): List<NearbyStop> {
        if (lat == null || lon == null || !lat.isFinite() || !lon.isFinite() || lat !in -90.0..90.0 || lon !in -180.0..180.0) return emptyList()
        return stops.values.asSequence().map { NearbyStop(it, distanceMetres(lat, lon, it.lat, it.lon)) }
            .filter { it.straightLineMetres <= maxMetres }
            .sortedWith(compareBy({ it.straightLineMetres }, { it.stop.id }))
            .take(limit.coerceIn(0, 12)).toList()
    }

    data class SearchResult(val journeys: List<LocalJourney>, val limitReached: Boolean)

    private data class State(val at: String, val legs: List<JourneyLeg>) {
        val usedPatterns = legs.map { it.pattern.id }.toSet()
        val routeSignature = legs.joinToString("/") { it.pattern.id + ":" + it.board.id + ":" + it.alight.id }
        val path = LocalJourney(legs)
    }

    /**
     * A bounded label search with separate optimization passes. Transfers require the exact same stop ID;
     * equal names, adjacent platforms and geometric proximity are not silently merged. Ride limits are
     * 3 boardings / 2 in-network changes by default. Each stop/depth retains up to 4 diverse labels, so
     * the result is a ranked candidate set, not a proof of global optimality.
     */
    fun search(
        from: String, targets: Set<String>, date: LocalDate, order: Order,
        maxBoardings: Int = 3, maxExpanded: Int = 60_000, resultLimit: Int = 6,
    ): SearchResult {
        val goals = targets.intersect(stops.keys)
        if (!validOn(date) || from !in stops || goals.isEmpty() || maxBoardings < 1 || resultLimit < 1) {
            return SearchResult(emptyList(), false)
        }
        if (from in goals) return SearchResult(listOf(LocalJourney(emptyList())), false)
        if (order == Order.BALANCED) {
            // Candidate pool combines each individual objective with a shared bounded search budget.
            val passes = listOf(Order.FEWEST_CHANGES, Order.CHEAPEST, Order.RIDE_TIME).map {
                search(from, goals, date, it, maxBoardings, (maxExpanded / 3).coerceAtLeast(1), resultLimit * 2)
            }
            val pool = passes.flatMap { it.journeys }.distinctBy { path ->
                path.legs.map { Triple(it.pattern.id, it.board.id, it.alight.id) }
            }
            return SearchResult(rank(pool, order).take(resultLimit), passes.any { it.limitReached } || pool.size > resultLimit)
        }
        val comparator = compareBy<State>(
            { score(it.path, order).first },
            { score(it.path, order).second },
            { it.legs.size }, { it.routeSignature }, { it.at },
        )
        val queue = PriorityQueue(comparator)
        queue.add(State(from, emptyList()))
        val labels = mutableMapOf<Pair<String, Int>, MutableList<State>>()
        val answers = mutableListOf<State>()
        var expanded = 0
        var pruned = false
        while (queue.isNotEmpty() && expanded < maxExpanded) {
            val state = queue.remove()
            val key = state.at to state.legs.size
            if (state.legs.isNotEmpty() && labels[key]?.none { it.routeSignature == state.routeSignature } != false) continue
            if (state.at in goals && state.legs.isNotEmpty()) {
                answers += state
                // Stop after a modest pool, but expose that the result set is incomplete.
                if (answers.size >= resultLimit * 4) { pruned = queue.isNotEmpty(); break }
                continue
            }
            if (state.legs.size >= maxBoardings) continue
            for ((p, i) in boardings[state.at].orEmpty()) {
                if (!p.runsOn(date) || p.id in state.usedPatterns) continue
                val board = stops.getValue(state.at)
                for (j in i + 1 until p.stopIds.size) {
                    if (++expanded > maxExpanded) { pruned = true; break }
                    val next = p.stopIds[j]
                    if (next == from || state.legs.any { it.board.id == next || it.alight.id == next } || next == state.at) continue
                    val duration = p.durationMinutes?.takeIf { it.size == p.stopIds.size }
                        ?.let { times -> (times[j] - times[i]).takeIf { it >= 0 } }
                    val out = State(next, state.legs + JourneyLeg(p, board, stops.getValue(next), duration))
                    val list = labels.getOrPut(next to out.legs.size) { mutableListOf() }
                    if (list.any { it.routeSignature == out.routeSignature }) continue
                    list += out
                    list.sortWith(comparator)
                    if (list.size > 4) {
                        pruned = true
                        val removed = list.removeAt(list.lastIndex)
                        if (removed == out) continue
                    }
                    queue.add(out)
                }
                if (expanded >= maxExpanded) break
            }
        }
        if (expanded >= maxExpanded && queue.isNotEmpty()) pruned = true
        val ordered = answers.distinctBy { it.routeSignature }.sortedWith(comparator)
            .take(resultLimit).map { LocalJourney(it.legs) }
        return SearchResult(ordered, pruned)
    }

    companion object {
        fun distanceMetres(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Int {
            val dLat = Math.toRadians(bLat - aLat)
            val dLon = Math.toRadians(bLon - aLon)
            val v = (sin(dLat / 2).pow(2) + cos(Math.toRadians(aLat)) * cos(Math.toRadians(bLat)) * sin(dLon / 2).pow(2)).coerceIn(0.0, 1.0)
            return (2 * 6_371_000 * asin(sqrt(v))).roundToInt()
        }

        fun rank(paths: List<LocalJourney>, order: Order): List<LocalJourney> {
            if (order != Order.BALANCED) return paths.sortedWith(compareBy({ score(it, order).first }, { score(it, order).second }))
            val known = paths.filter { it.fareEgp != null && it.rideMinutes != null }
            val minFare = known.minOfOrNull { it.fareEgp!! } ?: 0.0
            val maxFare = known.maxOfOrNull { it.fareEgp!! } ?: minFare
            val minRide = known.minOfOrNull { it.rideMinutes!! } ?: 0.0
            val maxRide = known.maxOfOrNull { it.rideMinutes!! } ?: minRide
            fun norm(x: Double, lo: Double, hi: Double) = if (lo == hi) 0.0 else (x - lo) / (hi - lo)
            return paths.sortedWith(compareBy<LocalJourney>({
                val fare = it.fareEgp; val ride = it.rideMinutes
                if (fare == null || ride == null) Double.MAX_VALUE
                else norm(fare, minFare, maxFare) + norm(ride, minRide, maxRide)
            }, { it.boardings }, { it.legs.joinToString("/") { leg -> leg.pattern.id + leg.board.id + leg.alight.id } }))
        }

        /** Unknown values go last, never count as zero. */
        fun score(path: LocalJourney, order: Order): Pair<Double, Double> = when (order) {
            Order.FEWEST_CHANGES -> path.boardings.toDouble() to (path.rideMinutes?.toDouble() ?: Double.MAX_VALUE)
            Order.CHEAPEST -> (path.fareEgp ?: Double.MAX_VALUE) to path.boardings.toDouble()
            Order.RIDE_TIME -> (path.rideMinutes?.toDouble() ?: Double.MAX_VALUE) to path.boardings.toDouble()
            Order.BALANCED -> path.boardings.toDouble() to (path.fareEgp ?: Double.MAX_VALUE)
        }
    }
}
