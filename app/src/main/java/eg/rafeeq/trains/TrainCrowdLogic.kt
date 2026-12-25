package eg.rafeeq.trains

import java.time.Instant

/** Local ride identity; the API reconciles it to the complete ENR run, not this segment. */
data class CrowdRide(val number: String, val date: String, val fromId: String, val toId: String,
                     val departMs: Long, val arriveMs: Long) {
    fun activeAt(now: Instant): Boolean = number.matches(Regex("[0-9]{1,5}")) &&
        fromId != toId && arriveMs > departMs && arriveMs - departMs <= 24 * 60 * 60_000L &&
        now.toEpochMilli() in (departMs - 15 * 60_000L)..(arriveMs + 6 * 60 * 60_000L)

    companion object {
        fun from(train: Train): CrowdRide? {
            val depart = TripTracker.parseInstantOrNull(train.departIso)?.toEpochMilli() ?: return null
            val arrive = TripTracker.parseInstantOrNull(train.arriveIso)?.toEpochMilli() ?: return null
            val shape = Regex("[0-9]{1,20}")
            if (!shape.matches(train.from.id) || !shape.matches(train.to.id)) return null
            return CrowdRide(train.number, train.date.toString(), train.from.id, train.to.id, depart, arrive)
        }
    }
}
data class StationSignal(val stationId: String, val observedMinute: Long)

/** Two independent, accurate phone fixes near one verified stop; never a public location assertion. */
class CrowdStationGate {
    private var candidate: String? = null
    private var firstAtMs = 0L
    private var lastAtMs = Long.MIN_VALUE
    private var lastOrder = Int.MIN_VALUE
    private var lastSentMs: Long? = null

    fun accept(position: LivePosition, fix: GpsFix, now: Instant): StationSignal? {
        val stop = position.nextStop
        val accuracy = fix.accuracyMetres
        val distance = position.distanceToNextStopMetres
        val at = fix.at.toEpochMilli()
        if (at <= lastAtMs) return null
        lastAtMs = at
        if (!TripTracker.usableFix(fix, now) || position.kind != LivePosition.Kind.GPS ||
            stop?.station?.hasVerifiedCoordinates != true || accuracy == null || distance == null ||
            distance + accuracy > TripTracker.ARRIVED_RADIUS_M || stop.orderIndex <= lastOrder) {
            candidate = null
            return null
        }
        if (candidate != stop.stationId || at-firstAtMs > 90_000L) {
            candidate = stop.stationId
            firstAtMs = at
            return null
        }
        if (at-firstAtMs < 10_000L || lastSentMs?.let { at-it < 60_000L } == true) return null
        lastOrder = stop.orderIndex
        lastSentMs = at
        candidate = null
        return StationSignal(stop.stationId, at / 60_000L)
    }
}
