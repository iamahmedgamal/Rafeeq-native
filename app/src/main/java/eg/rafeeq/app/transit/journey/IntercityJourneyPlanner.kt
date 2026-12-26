package eg.rafeeq.app.transit.journey

import eg.rafeeq.app.transit.unified.UnifiedDeparture
import eg.rafeeq.app.transit.unified.UnifiedTripPayload
import java.time.LocalDate
import java.time.LocalDateTime

/** One actual long-distance provider result, plus source-recorded local ride paths and explicit connector gaps. */
object IntercityJourneyPlanner {
    enum class EndKind { AT_TERMINAL, LOCAL_PATH, NOT_SELECTED, COORDINATES_UNAVAILABLE, NO_LOCAL_PATH, DATE_UNKNOWN, SEARCH_LIMIT }
    enum class Connection { AT_TERMINAL, UNCONFIRMED, ESTIMATED_RIDE_EXCEEDS_AVAILABLE, TIME_UNKNOWN }
    data class Terminal(val key: String, val name: String, val lat: Double?, val lon: Double?)
    data class LocalEnd(val stopId: String?, val atTerminal: Boolean)
    data class Access(
        val kind: EndKind, val terminal: Terminal, val path: LocalJourney? = null, val nearby: NearbyStop? = null,
        val limitReached: Boolean = false,
    ) {
        val resolved get() = kind == EndKind.AT_TERMINAL || kind == EndKind.LOCAL_PATH
        val fare: Double? get() = when (kind) { EndKind.AT_TERMINAL -> 0.0; EndKind.LOCAL_PATH -> path?.fareEgp; else -> null }
        val ride: Double? get() = when (kind) { EndKind.AT_TERMINAL -> 0.0; EndKind.LOCAL_PATH -> path?.rideMinutes; else -> null }
    }
    data class Candidate(
        val departure: UnifiedDeparture, val before: Access, val after: Access, val connection: Connection,
    ) {
        val listedFare: Double? get() = if (listOf(before.fare, departure.fareEgp, after.fare).all { it != null })
            before.fare!! + departure.fareEgp!! + after.fare!! else null
        val rideMinutes: Double? get() = if (listOf(before.ride, departure.durationMinutes?.toDouble(), after.ride).all { it != null })
            before.ride!! + departure.durationMinutes!!.toDouble() + after.ride!! else null
        val knownFareSubtotal: Double? get() = listOfNotNull(before.fare, departure.fareEgp, after.fare).takeIf {
            departure.fareEgp != null || before.path?.fareEgp != null || after.path?.fareEgp != null
        }?.sum()
        val localBoardings get() = (before.path?.boardings ?: 0) + (after.path?.boardings ?: 0)
        val unresolvedCount get() = listOf(before, after).count { !it.resolved }
    }
    data class Results(val candidates: List<Candidate>, val limited: Boolean)

    fun terminals(d: UnifiedDeparture): Pair<Terminal, Terminal> = when (val p = d.payload) {
        is UnifiedTripPayload.Rail -> {
            val a = p.train.from; val b = p.train.to
            Terminal("enr:" + a.id, d.fromName, a.latitude.takeIf { a.hasVerifiedCoordinates }, a.longitude.takeIf { a.hasVerifiedCoordinates }) to
                Terminal("enr:" + b.id, d.toName, b.latitude.takeIf { b.hasVerifiedCoordinates }, b.longitude.takeIf { b.hasVerifiedCoordinates })
        }
        is UnifiedTripPayload.Coach -> Terminal(d.operatorId + ":" + p.boardingId, d.fromName, p.trip.fromLatitude, p.trip.fromLongitude) to
            Terminal(d.operatorId + ":" + p.alightingId, d.toName, p.trip.toLatitude, p.trip.toLongitude)
    }

    fun access(graph: JourneyGraph, local: LocalEnd, terminal: Terminal, date: LocalDate?, outbound: Boolean, order: JourneyGraph.Order): Access {
        if (local.atTerminal) return Access(EndKind.AT_TERMINAL, terminal)
        val stop = local.stopId ?: return Access(EndKind.NOT_SELECTED, terminal)
        if (date == null) return Access(EndKind.DATE_UNKNOWN, terminal)
        if (terminal.lat == null || terminal.lon == null) return Access(EndKind.COORDINATES_UNAVAILABLE, terminal)
        val nearby = graph.nearby(terminal.lat, terminal.lon, limit = 8)
        if (nearby.isEmpty()) return Access(EndKind.NO_LOCAL_PATH, terminal)
        if (stop !in graph.stops || !graph.validOn(date)) return Access(EndKind.NO_LOCAL_PATH, terminal)
        val byId = nearby.associateBy { it.stop.id }
        var limited = false
        val paths = if (outbound) {
            val result = graph.search(stop, byId.keys, date, order, resultLimit = 4)
            limited = result.limitReached
            result.journeys.mapNotNull { path -> byId[path.legs.lastOrNull()?.alight?.id ?: stop]?.let { path to it } }
        } else {
            nearby.flatMap { n ->
                val result = graph.search(n.stop.id, setOf(stop), date, order, maxExpanded = 20_000, resultLimit = 3)
                limited = limited || result.limitReached
                result.journeys.map { path -> path to n }
            }
        }
        val orderedPaths = JourneyGraph.rank(paths.map { it.first }, order)
        val best = paths.minWithOrNull(compareBy<Pair<LocalJourney, NearbyStop>>(
            { orderedPaths.indexOf(it.first) }, { it.second.straightLineMetres }, { it.second.stop.id },
        )) ?: return Access(if (limited) EndKind.SEARCH_LIMIT else EndKind.NO_LOCAL_PATH, terminal, limitReached = limited)
        return Access(EndKind.LOCAL_PATH, terminal, best.first, best.second, limited)
    }

    /** No new network calls. Limit to 80 actual returned departures and cache each exact station/day pair. */
    fun combine(
        graph: JourneyGraph, departures: List<UnifiedDeparture>, from: LocalEnd, to: LocalEnd,
        day: LocalDate, order: JourneyGraph.Order, readyMinute: Int? = null,
    ): Results {
        val ready = readyMinute?.takeIf { it in 0..1439 }?.let { day.atStartOfDay().plusMinutes(it.toLong()) }
        val cache = mutableMapOf<String, Access>()
        var wasLimited = departures.size > 80
        var accessSearches = 0
        fun cachedAccess(key: String, side: LocalEnd, terminal: Terminal, date: LocalDate?, outbound: Boolean): Access {
            return cache.getOrPut(key) {
                if (!side.atTerminal && side.stopId != null && accessSearches++ >= 8) {
                    wasLimited = true
                    Access(EndKind.SEARCH_LIMIT, terminal, limitReached = true)
                } else access(graph, side, terminal, date, outbound, order)
            }
        }
        val candidates = departures.take(80).mapNotNull { departure ->
            if (ready != null && departure.departure?.isBefore(ready) == true) return@mapNotNull null
            val (a, b) = terminals(departure)
            val departureDay = departure.departure?.toLocalDate() ?: day
            val arrivalDay = departure.arrival?.toLocalDate() // never assume arrival is on the travel day
            val before = cachedAccess("before:" + a + ":" + departureDay, from, a, departureDay, true)
            val after = cachedAccess("after:" + b + ":" + arrivalDay, to, b, arrivalDay, false)
            wasLimited = wasLimited || before.limitReached || after.limitReached
            val connection = when {
                from.atTerminal -> Connection.AT_TERMINAL
                ready == null || departure.departure == null -> Connection.TIME_UNKNOWN
                before.ride != null && ready.plusSeconds(kotlin.math.ceil(before.ride!! * 60).toLong()).isAfter(departure.departure) ->
                    Connection.ESTIMATED_RIDE_EXCEEDS_AVAILABLE
                else -> Connection.UNCONFIRMED
            }
            Candidate(departure, before, after, connection)
        }
        val completeMetrics = candidates.filter { it.listedFare != null && it.rideMinutes != null }
        val minFare = completeMetrics.minOfOrNull { it.listedFare!! } ?: 0.0
        val maxFare = completeMetrics.maxOfOrNull { it.listedFare!! } ?: minFare
        val minRide = completeMetrics.minOfOrNull { it.rideMinutes!! } ?: 0.0
        val maxRide = completeMetrics.maxOfOrNull { it.rideMinutes!! } ?: minRide
        fun normalized(value: Double, min: Double, max: Double) = if (min == max) 0.0 else (value - min) / (max - min)
        fun primary(c: Candidate): Double = when (order) {
            JourneyGraph.Order.CHEAPEST -> c.listedFare ?: Double.MAX_VALUE
            JourneyGraph.Order.RIDE_TIME -> c.rideMinutes ?: Double.MAX_VALUE
            JourneyGraph.Order.FEWEST_CHANGES -> if (c.unresolvedCount == 0) c.localBoardings.toDouble() else Double.MAX_VALUE
            JourneyGraph.Order.BALANCED -> if (c.listedFare != null && c.rideMinutes != null)
                normalized(c.listedFare!!, minFare, maxFare) + normalized(c.rideMinutes!!, minRide, maxRide) else Double.MAX_VALUE
        }
        val sorted = candidates.sortedWith(compareBy<Candidate>(
            { it.connection == Connection.ESTIMATED_RIDE_EXCEEDS_AVAILABLE }, { it.unresolvedCount },
            { primary(it) }, { it.departure.departure ?: LocalDateTime.MAX }, { it.departure.id },
        ))
        return Results(sorted.take(6), wasLimited || sorted.size > 6)
    }
}
