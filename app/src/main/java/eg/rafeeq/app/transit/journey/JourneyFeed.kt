package eg.rafeeq.app.transit.journey

import eg.rafeeq.app.transit.MiniJson
import java.time.LocalDate

/** Reads the attributed, compact TfC GTFS derivative. Invalid evidence never becomes a route. */
object JourneyFeed {
    const val ASSET = "data/cairo-tfc-journey-v2.json"
    const val SOURCE_URL = "https://data.transportforcairo.com/data/cairo/gtfs-for-public-road-transport/"
    data class Loaded(val graph: JourneyGraph, val publisher: String, val licence: String, val version: String, val readAt: String)
    private fun obj(v: Any?): Map<*, *>? = v as? Map<*, *>
    private fun str(v: Any?): String = v as? String ?: ""
    private fun num(v: Any?): Double? = (v as? Number)?.toDouble()?.takeIf { it.isFinite() }
    private fun list(v: Any?): List<*> = v as? List<*> ?: emptyList<Any?>()

    fun read(text: String): Loaded? = runCatching {
        val root = obj(MiniJson.parse(text)) ?: return null
        if (str(root["sourceUrl"]) != SOURCE_URL || str(root["license"]) != "CC-BY-4.0") return null
        val first = LocalDate.parse(str(root["validFrom"]))
        val last = LocalDate.parse(str(root["validUntil"]))
        if (first.isAfter(last)) return null
        val stopRows = list(root["stops"])
        val patternRows = list(root["patterns"])
        if (stopRows.size !in 1..20_000 || patternRows.size !in 1..10_000) return null
        val stops = linkedMapOf<String, JourneyStop>()
        for (raw in stopRows) {
            val row = obj(raw) ?: return null
            val id = str(row["id"])
            val ar = str(row["ar"]); val en = str(row["en"])
            val lat = num(row["lat"]) ?: return null
            val lon = num(row["lon"]) ?: return null
            if (id.isBlank() || id in stops || ar.isBlank() && en.isBlank() ||
                lat !in -90.0..90.0 || lon !in -180.0..180.0 || lat == 0.0 && lon == 0.0) return null
            stops[id] = JourneyStop(id, ar, en, lat, lon)
        }
        val patterns = arrayListOf<JourneyPattern>()
        val ids = hashSetOf<String>()
        for (raw in patternRows) {
            val row = obj(raw) ?: return null
            val id = str(row["id"]); val routeId = str(row["routeId"])
            val agency = str(row["agency"])
            val stopsOnRoute = list(row["stopIds"]).map { str(it) }
            val mask = num(row["weekdayMask"]) ?: return null
            if (id.isBlank() || !ids.add(id) || routeId.isBlank() || agency.isBlank() ||
                stopsOnRoute.size !in 2..500 || stopsOnRoute.any { it !in stops } || mask !in 1.0..127.0 || mask % 1 != 0.0) return null
            // Agency policy: sourced CTA fare only, never a microbus fare.
            val fare = num(row["fareEgp"])?.takeIf { it >= 0.0 && agency in setOf("CTA", "CTA_GRN") }
            val offsets = list(row["durationMinutes"]).mapNotNull(::num).takeIf { values ->
                str(row["timingKind"]) == "sample_template" && values.size == stopsOnRoute.size &&
                    values.all { it >= 0 && it <= 24 * 60 } && values.zipWithNext().all { (a, b) -> a <= b }
            }
            patterns += JourneyPattern(id, routeId, agency, str(row["ar"]), str(row["en"]),
                str(row["shortName"]), mask.toInt(), stopsOnRoute, fare, offsets)
        }
        Loaded(JourneyGraph(stops, patterns, first, last), str(root["publisher"]), str(root["license"]), str(root["version"]), str(root["readAt"]))
    }.getOrNull()
}
