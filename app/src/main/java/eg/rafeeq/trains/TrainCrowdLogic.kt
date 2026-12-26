package eg.rafeeq.trains

import java.time.Instant

/** Local ride identity; the API reconciles it to the complete ENR run, not this segment. */
data class CrowdRide(val number: String, val date: String, val fromId: String, val toId: String,
                     val departMs: Long, val arriveMs: Long) {
    fun activeAt(now: Instant): Boolean = number.matches(Regex("[0-9]{1,5}")) &&
        fromId != toId && arriveMs > departMs && arriveMs - departMs <= 24 * 60 * 60_000L &&
        now.toEpochMilli() in (departMs - 15 * 60_000L)..(departMs + 24 * 60 * 60_000L)

    /** A departed trip remains reachable for private phone tracking even when the public-crowd pilot is off. */
    fun eligibleForDepartedEntry(now: Instant): Boolean =
        activeAt(now) && now.toEpochMilli() >= departMs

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
data class StationSignal(val stationId: String, val observedMinute: Long, val previousStationId: String, val previousObservedMinute: Long)

/** Permission callbacks cannot transfer consent to another ride or another account. */
data class CrowdConsentGrant(val ride: CrowdRide, val uid: String) {
    fun permits(currentRide: CrowdRide, currentUid: String?): Boolean =
        uid.isNotBlank() && ride == currentRide && uid == currentUid
}

/** Two distinct verified stations, each with two fixes; no exact route or raw GPS sent. */
class CrowdStationGate {
    private var candidate: String? = null
    private var firstAtMs = 0L
    private var lastAtMs = Long.MIN_VALUE
    private var lastOrder = Int.MIN_VALUE
    private var lastSentMs: Long? = null
    private data class Anchor(val id:String,val order:Int,val atMs:Long,val lat:Double,val lon:Double)
    private var anchor: Anchor?=null
    var routeConfirmed: Boolean=false
        private set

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
        val station=stop.station ?: return null
        val lat=station.latitude ?: return null
        val lon=station.longitude ?: return null
        if (!lat.isFinite()||!lon.isFinite()||lat !in -90.0..90.0||lon !in -180.0..180.0)return null
        val next=Anchor(stop.stationId,stop.orderIndex,at,lat,lon)
        val previous=anchor
        if(previous==null){
            anchor=next
            lastOrder=stop.orderIndex
            candidate=null
            return null // One station alone is not evidence of movement along this train.
        }
        val distanceMetres=TripTracker.haversineMetres(previous.lat,previous.lon,next.lat,next.lon).toDouble()
        val elapsedHours=(at-previous.atMs)/3_600_000.0
        if(next.order<=previous.order||next.id==previous.id||distanceMetres<500||
            elapsedHours<=0||distanceMetres/1000.0/elapsedHours>250||
            at/60_000L<=previous.atMs/60_000L)return null
        // Preserve the preceding station on the outbound claim only; backend verifies route/direction/sanity.
        // No speed is published. Slow/delayed travel is allowed, no minimum speed.
        anchor=next
        lastOrder=stop.orderIndex
        lastSentMs=at
        candidate=null
        routeConfirmed=true
        return StationSignal(stop.stationId,at/60_000L,previous.id,previous.atMs/60_000L)
    }
}
