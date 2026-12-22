package eg.rafeeq.trains

import java.time.Instant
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
 * - APPROACHING_RADIUS_M = 2,000 m from the next station, or ETA ≤ 3 min by schedule.
 * - ARRIVED_RADIUS_M = 300 m from a station.
 * - Delay is reported only when the GPS says the rider is ≥ 10 min behind the
 *   timetable at a stop the timetable says they already passed.
 *
 * Stations without verified coordinates ([EnrStation.hasVerifiedCoordinates] =
 * false, 21 of 39) cannot raise GPS alerts: the tracker falls back to
 * schedule progress for them and says so in [LivePosition.kind] =
 * SCHEDULE_ESTIMATE. It never invents a distance.
 */

/** One GPS fix, in the tracker's own units. */
data class GpsFix(val latitude: Double, val longitude: Double, val at: Instant, val accuracyMetres: Float? = null)

object TripTracker {
    const val APPROACHING_RADIUS_M = 2_000
    const val ARRIVED_RADIUS_M = 300
    const val DELAY_REPORT_MIN = 10

    fun haversineMetres(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Int {
        val r = PI / 180.0
        val dLat = (lat2 - lat1) * r
        val dLng = (lng2 - lng1) * r
        val a = sin(dLat / 2) * sin(dLat / 2) +
            cos(lat1 * r) * cos(lat2 * r) * sin(dLng / 2) * sin(dLng / 2)
        return (6_371_000 * 2 * atan2(sqrt(a), sqrt(1 - a))).toInt()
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
        if (stops.isEmpty()) {
            return TrackerEvaluation(
                position = LivePosition(
                    kind = LivePosition.Kind.SCHEDULE_ESTIMATE, trainNumber = train.number,
                    date = train.date, nextStop = null, distanceToNextStopMetres = null,
                    etaToNextStopMin = null,
                    scheduleProgress = scheduleProgress(train, now),
                    updatedAt = now,
                ),
                events = emptyList(),
            )
        }
        // The rider's alighting station bounds the trip: stops after it are not "next".
        val relevant = stops.filter { it.orderIndex <= (train.stops.lastOrNull()?.orderIndex ?: Int.MAX_VALUE) }
        val upcoming = relevant.filter { stop ->
            val departMs = stop.departIso?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() }
            departMs == null || departMs >= now.toEpochMilli() - 60_000L
        }
        val next = upcoming.firstOrNull()
        val station = next?.station
        val distance = if (station?.hasVerifiedCoordinates == true && station.latitude != null && station.longitude != null) {
            haversineMetres(fix.latitude, fix.longitude, station.latitude, station.longitude)
        } else null

        val events = mutableListOf<TripUpdate>()
        if (next != null && distance != null) {
            if (distance <= ARRIVED_RADIUS_M && state.lastArrivedStopId != next.stationId) {
                events += TripUpdate.Arrived(next)
                state.lastArrivedStopId = next.stationId
            } else if (distance <= APPROACHING_RADIUS_M && state.lastApproachingStopId != next.stationId) {
                val eta = etaToStop(next, now)
                events += TripUpdate.Approaching(next, distance, eta)
                state.lastApproachingStopId = next.stationId
            }
        }
        // Delay: GPS is near a stop the timetable says the train left ≥10 min ago,
        // and the rider is still there (within the arrived radius of that stop).
        val delay = delayAt(train, stops, fix, now)
        if (delay != null && delay >= DELAY_REPORT_MIN && state.lastDelayReportedMin != delay) {
            events += TripUpdate.Delayed(delay, stops.firstOrNull { it.stationId == state.lastArrivedStopId })
            state.lastDelayReportedMin = delay
        }
        val position = LivePosition(
            kind = if (distance != null) LivePosition.Kind.GPS else LivePosition.Kind.SCHEDULE_ESTIMATE,
            trainNumber = train.number, date = train.date, nextStop = next,
            distanceToNextStopMetres = distance,
            etaToNextStopMin = next?.let { etaToStop(it, now) },
            scheduleProgress = scheduleProgress(train, now),
            updatedAt = now,
        )
        return TrackerEvaluation(position, events)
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
        val min = ((arrive - now.toEpochMilli()) / 60_000).toInt()
        return min.coerceAtLeast(0)
    }

    /**
     * Minutes behind timetable, from GPS: the rider is within the arrived radius
     * of a stop whose scheduled departure is ≥10 min in the past, while the NEXT
     * stop is still ahead. Null when nothing can be said honestly.
     */
    private fun delayAt(train: Train, stops: List<TrainStop>, fix: GpsFix, now: Instant): Int? {
        for (stop in stops) {
            val station = stop.station ?: continue
            if (!station.hasVerifiedCoordinates || station.latitude == null || station.longitude == null) continue
            val dist = haversineMetres(fix.latitude, fix.longitude, station.latitude, station.longitude)
            if (dist > ARRIVED_RADIUS_M) continue
            val depart = stop.departIso?.let { runCatching { Instant.parse(it).toEpochMilli() }.getOrNull() } ?: continue
            val behindMin = ((now.toEpochMilli() - depart) / 60_000).toInt()
            if (behindMin >= DELAY_REPORT_MIN) return behindMin
        }
        return null
    }
}

/** Mutable de-duplication state, held by the service (one trip at a time). */
class TrackerState {
    var lastApproachingStopId: String? = null
    var lastArrivedStopId: String? = null
    var lastDelayReportedMin: Int? = null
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

data class TrackerEvaluation(val position: LivePosition, val events: List<TripUpdate>)
