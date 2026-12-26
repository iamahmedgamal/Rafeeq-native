package eg.rafeeq.trains

import java.time.Instant
import java.time.Duration
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Live trip tracking — pure, testable logic (no Android APIs here).
 *
 * Modelled on the Egypt Transport reference app's LocationTrackingService
 * (foreground service, "You are approaching station" / "You have arrived"):
 * while the user rides a train, the phone's own GPS is matched against the
 * trip's stops; the user gets an approaching alert, an arrived alert, and a
 * schedule-derived delay note. Nothing here claims to know where the TRAIN is
 * from ENR — there is no public ENR vehicle-position feed (see TRAINS_PLAN.md
 * §3). What is tracked is the RIDER's phone on a trip whose timetable we know.
 *
 * Thresholds (tunable, kept as constants HERE — they are behaviour, not data):
 * - APPROACHING_RADIUS_M = 2,000 m; ARRIVED_RADIUS_M = 300 m. The entire accuracy radius
 *   must be within the threshold; stale, imprecise and invalid fixes give schedule estimates only.
 * - Delay is reported only when the GPS says the rider is ≥ 10 min behind the
 *   timetable at a stop the timetable says they already passed.
 *
 * Stations without verified coordinates ([EnrStation.hasVerifiedCoordinates] =
 * false) cannot raise GPS alerts: the tracker falls back to
 * schedule progress for them and says so in [LivePosition.kind] =
 * SCHEDULE_ESTIMATE. It never invents a distance.
 */

/** One GPS fix, in the tracker's own units. */
data class GpsFix(val latitude: Double, val longitude: Double, val at: Instant, val accuracyMetres: Float? = null)

object TripTracker {
    const val APPROACHING_RADIUS_M = 2_000
    const val ARRIVED_RADIUS_M = 300
    const val DELAY_REPORT_MIN = 10
    const val MAX_FIX_AGE_MS = 90_000L
    const val MAX_ACCURACY_METRES = 100f
    const val NO_VALID_FIX_TIMEOUT_MS = 5 * 60_000L
    const val MAX_SESSION_MS = 24 * 60 * 60_000L

    /** Monotonic clock, independent of device wall-clock changes and arrival of another GPS callback. */
    fun sessionExpired(startedElapsedMs: Long, lastValidFixElapsedMs: Long?, nowElapsedMs: Long): Boolean =
        nowElapsedMs < startedElapsedMs ||
            nowElapsedMs - startedElapsedMs >= MAX_SESSION_MS ||
            nowElapsedMs - (lastValidFixElapsedMs ?: startedElapsedMs) >= NO_VALID_FIX_TIMEOUT_MS

    private fun validCoordinates(lat: Double, lon: Double): Boolean =
        lat.isFinite() && lon.isFinite() && lat in -90.0..90.0 && lon in -180.0..180.0 &&
            !(lat == 0.0 && lon == 0.0)

    fun usableFix(fix: GpsFix, now: Instant): Boolean {
        val accuracy = fix.accuracyMetres ?: return false
        val age = Duration.between(fix.at, now).toMillis()
        return validCoordinates(fix.latitude, fix.longitude) && accuracy.isFinite() &&
            accuracy in 0f..MAX_ACCURACY_METRES && age in 0L..MAX_FIX_AGE_MS
    }

    fun haversineMetres(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Int {
        val r = PI / 180.0
        val dLat = (lat2 - lat1) * r
        val dLng = (lng2 - lng1) * r
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(lat1 * r) * cos(lat2 * r) * sin(dLng / 2) * sin(dLng / 2)
        return (6_371_000 * 2 * atan2(sqrt(a.coerceIn(0.0, 1.0)), sqrt((1 - a).coerceIn(0.0, 1.0)))).toInt()
    }

    /**
     * Evaluate one GPS fix against a trip. Returns the position to display plus
     * any events to raise (at most one approaching + one arrived per call; the
     * service de-duplicates across fixes with [TrackerState]).
     */
    fun evaluate(
        train: Train,
        stops: List<TrainStop>,
        fix: GpsFix,
        state: TrackerState,
        now: Instant = fix.at,
    ): TrackerEvaluation {
        // Only the exact passenger segment is eligible. Missing endpoints, duplicate endpoint
        // identities or reversed/ambiguous ordering cannot honestly identify a GPS stop.
        val ordered = stops.sortedBy { it.orderIndex }
        val from = ordered.singleOrNull { it.stationId == train.from.id }
        val to = ordered.singleOrNull { it.stationId == train.to.id }
        val relevant = if (from != null && to != null && from.orderIndex < to.orderIndex &&
            ordered.map { it.orderIndex }.distinct().size == ordered.size
        ) ordered.filter { it.orderIndex in from.orderIndex..to.orderIndex } else emptyList()
        val scheduleNext = relevant.firstOrNull { stop ->
            val departure = parseInstantOrNull(stop.departIso) ?: parseInstantOrNull(stop.arriveIso)
            stop.orderIndex >= (state.lastArrivedOrder ?: Int.MIN_VALUE) &&
                departure != null && !departure.isBefore(now.minusSeconds(60))
        }
        fun estimate() = TrackerEvaluation(
            position = LivePosition(
                kind = LivePosition.Kind.SCHEDULE_ESTIMATE, trainNumber = train.number,
                date = train.date, nextStop = scheduleNext, distanceToNextStopMetres = null,
                etaToNextStopMin = scheduleNext?.let { etaToStop(it, now) },
                scheduleProgress = scheduleProgress(train, now), updatedAt = now,
            ),
            events = emptyList(),
        )
        if (relevant.isEmpty() || !usableFix(fix, now)) return estimate()
        val accuracy = fix.accuracyMetres ?: return estimate()
        val candidates = relevant.mapNotNull { stop ->
            val station = stop.station ?: return@mapNotNull null
            val lat = station.latitude ?: return@mapNotNull null
            val lon = station.longitude ?: return@mapNotNull null
            if (!station.hasVerifiedCoordinates || !validCoordinates(lat, lon)) return@mapNotNull null
            stop to haversineMetres(fix.latitude, fix.longitude, lat, lon)
        }
        // A timetable alone must never skip a late destination. Arrival uses the actual phone fix,
        // only when it matches one station in the selected segment. A second possible match is
        // ambiguous; do not issue alerts or mutate state in that case.
        val possibleArrivals = candidates.filter { (_, distance) -> distance - accuracy <= ARRIVED_RADIUS_M }
        if (possibleArrivals.size > 1) return estimate()
        val arrival = possibleArrivals.singleOrNull()?.takeIf { (_, distance) ->
            distance + accuracy <= ARRIVED_RADIUS_M
        }
        val events = mutableListOf<TripUpdate>()
        if (arrival != null) {
            val (stop, distance) = arrival
            if (stop.orderIndex < (state.lastArrivedOrder ?: Int.MIN_VALUE)) return estimate()
            if (state.lastArrivedOrder != stop.orderIndex) {
                events += TripUpdate.Arrived(stop)
                state.lastArrivedOrder = stop.orderIndex
                state.lastArrivedStopId = stop.stationId
            }
            val departed = parseInstantOrNull(stop.departIso)
            val delay = departed?.let { Duration.between(it, fix.at).toMinutes() }
                ?.takeIf { it >= DELAY_REPORT_MIN }?.coerceAtMost(Int.MAX_VALUE.toLong())?.toInt()
            if (delay != null && (state.lastDelayStopId != stop.stationId || state.lastDelayReportedMin != delay)) {
                events += TripUpdate.Delayed(delay, stop)
                state.lastDelayReportedMin = delay
                state.lastDelayStopId = stop.stationId
            }
            return TrackerEvaluation(
                position = LivePosition(
                    kind = LivePosition.Kind.GPS, trainNumber = train.number, date = train.date,
                    nextStop = stop, distanceToNextStopMetres = distance,
                    etaToNextStopMin = null, scheduleProgress = scheduleProgress(train, now),
                    updatedAt = fix.at,
                ), events = events,
            )
        }
        // After GPS-confirmed arrival, look only at the following route stop, never a station
        // farther back. Before that use the timetable for the approaching candidate, explicitly
        // not as live evidence. A far-away phone produces schedule estimate only.
        val next = state.lastArrivedOrder?.let { index -> relevant.firstOrNull { it.orderIndex > index } }
            ?: if (state.lastArrivedOrder == null) scheduleNext else null
        val distance = candidates.firstOrNull { it.first.orderIndex == next?.orderIndex }?.second
        if (next == null || distance == null || distance + accuracy > APPROACHING_RADIUS_M) return estimate()
        if (distance - accuracy > ARRIVED_RADIUS_M && state.lastApproachingStopId != next.stationId) {
            events += TripUpdate.Approaching(next, distance, etaToStop(next, now))
            state.lastApproachingStopId = next.stationId
        }
        return TrackerEvaluation(
            position = LivePosition(
                kind = LivePosition.Kind.GPS, trainNumber = train.number, date = train.date,
                nextStop = next, distanceToNextStopMetres = distance,
                etaToNextStopMin = null, // GPS alone cannot predict arrival time from a straight-line distance.
                scheduleProgress = scheduleProgress(train, now), updatedAt = fix.at,
            ), events = events,
        )
    }

    /** Schedule-derived progress 0.0–1.0 between departure and arrival, or null. */
    fun scheduleProgress(train: Train, now: Instant): Double? {
        val depart = parseInstantOrNull(train.departIso)?.toEpochMilli() ?: return null
        val arrive = parseInstantOrNull(train.arriveIso)?.toEpochMilli() ?: return null
        if (arrive <= depart) return null
        return ((now.toEpochMilli() - depart).toDouble() / (arrive - depart)).coerceIn(0.0, 1.0)
    }

    private fun etaToStop(stop: TrainStop, now: Instant): Int? {
        val arrive = stop.arriveIso?.let { parseInstantOrNull(it)?.toEpochMilli() } ?: return null
        if (arrive < now.toEpochMilli()) return null
        return ((arrive - now.toEpochMilli()) / 60_000).coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    }

    /**
     * An ENR time as an Instant, whatever shape it arrived in (review, 22 Dec). The board's times come with an
     * offset ("+02:00"), and `Instant.parse` only reads the UTC shape; the fallbacks read the offset form and then a
     * bare wall clock, which the timetable publishes as Cairo time. Null means the string was not a time at all.
     */
    internal fun parseInstantOrNull(iso: String?): java.time.Instant? {
        val raw = iso?.trim().orEmpty()
        if (raw.isEmpty()) return null
        runCatching { return java.time.Instant.parse(raw) }
        runCatching { return java.time.OffsetDateTime.parse(raw).toInstant() }
        runCatching {
            return java.time.LocalDateTime.parse(raw)
                .atZone(java.time.ZoneId.of("Africa/Cairo")).toInstant()
        }
        return null
    }

}

/** Mutable de-duplication state, held by the service (one trip at a time). */
class TrackerState {
    var lastApproachingStopId: String? = null
    var lastArrivedStopId: String? = null
    var lastArrivedOrder: Int? = null
    var lastDelayStopId: String? = null
    var lastDelayReportedMin: Int? = null
}

data class TrackerEvaluation(val position: LivePosition, val events: List<TripUpdate>)
