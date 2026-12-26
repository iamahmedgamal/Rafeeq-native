package eg.rafeeq.trains

import java.net.URLEncoder
import java.time.Instant
import org.json.JSONArray
import org.json.JSONObject

internal enum class EnrPlaceState { AVAILABLE, SOLD, UNAVAILABLE }
internal data class EnrPlace(val number: String, val x: Double, val y: Double, val state: EnrPlaceState)
internal data class EnrCoachMap(val id: String, val coach: String, val classCode: String, val seats: List<EnrPlace>)
internal data class EnrTrainMap(val coaches: List<EnrCoachMap>, val readAt: Instant)

/** One opt-in GET for one exact train/segment/date, never for the entire daily board. */
internal class EnrSeatMapClient(private val http: EnrHttp = UrlConnectionEnrHttp()) {
    suspend fun fetch(train: Train): EnrTrainMap? {
        if (!train.number.matches(Regex("\\d{1,5}")) || train.from.id == train.to.id) return null
        val url = EnrEndpoints.SEARCH + "?" + listOf(
            "from" to train.from.id, "to" to train.to.id, "departureDate" to train.date.toString(),
            "trainNumber" to train.number, "transfers" to "false", "with_reservations" to "true",
            "without_reservations" to "false", "skip_places_information" to "false", "project" to "enr",
        ).joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, Charsets.UTF_8.name())}" }
        val body = http.get(url) ?: return null
        return parse(body, train, Instant.now())
    }

    fun parse(body: String, train: Train, readAt: Instant): EnrTrainMap? = runCatching {
        val routes = JSONArray(body)
        val matches = (0 until routes.length()).mapNotNull { i ->
            val steps = routes.optJSONObject(i)?.optJSONArray("steps") ?: return@mapNotNull null
            if (steps.length() != 1) return@mapNotNull null
            val step = steps.optJSONObject(0) ?: return@mapNotNull null
            if (step.optJSONObject("from")?.optString("id") != train.from.id ||
                step.optJSONObject("to")?.optString("id") != train.to.id ||
                step.optString("fromDate").take(10) != train.date.toString() ||
                cairoStamp(step.optString("fromDate")) != cairoStamp(train.departIso) ||
                cairoStamp(step.optString("finishDate")) != cairoStamp(train.arriveIso) ||
                step.optJSONObject("train")?.optString("name") != train.number
            ) return@mapNotNull null
            step
        }
        // Ambiguity or incomplete layout is not a reason to fabricate a seat map.
        val matched = matches.singleOrNull() ?: return null
        val source = matched.optJSONObject("train")?.optJSONArray("servicePoints") ?: return null
        if (source.length() == 0 || source.length() > 40) return null
        val coaches = (0 until source.length()).map { i ->
            val c = source.optJSONObject(i) ?: return null
            val id = c.optString("id").takeIf { it.isNotBlank() } ?: return null
            val name = c.optString("name").takeIf { it.isNotBlank() } ?: return null
            val clazz = c.optJSONObject("coachClass")?.optString("shortName")?.takeIf { it.isNotBlank() } ?: return null
            val reported = nonNegativeInt(c.optJSONObject("params")?.opt("seatCount")) ?: return null
            val places = c.optJSONArray("places") ?: return null
            if (places.length() == 0 || places.length() > 200) return null
            val seats = (0 until places.length()).mapNotNull { j ->
                val p = places.optJSONObject(j) ?: return null
                // Only actual seats; provider can describe walls, doors and other non-seat geometry too.
                if (p.optJSONObject("params")?.optString("kind") != "seat") return@mapNotNull null
                val number = p.optString("number").takeIf { it.isNotBlank() } ?: return null
                val xy = p.optJSONObject("topLeft") ?: return null
                val x = xy.optDouble("x")
                val y = xy.optDouble("y")
                if (!x.isFinite() || !y.isFinite() || x !in 0.0..10000.0 || y !in 0.0..10000.0) return null
                val available = p.opt("available") as? Boolean ?: return null
                val locked = p.opt("locked") as? Boolean ?: return null
                val sold = p.opt("sold") as? Boolean ?: return null
                if (available && (locked || sold)) return null
                val state = when {
                    available -> EnrPlaceState.AVAILABLE
                    sold -> EnrPlaceState.SOLD
                    else -> EnrPlaceState.UNAVAILABLE
                }
                EnrPlace(number, x, y, state)
            }
            if (seats.isEmpty() || seats.map { it.number }.distinct().size != seats.size ||
                seats.map { it.x to it.y }.distinct().size != seats.size ||
                seats.count { it.state == EnrPlaceState.AVAILABLE } != reported) return null
            EnrCoachMap(id, name, clazz, seats)
        }
        if (coaches.map { it.id }.distinct().size != coaches.size) return null
        val rawTotal = matched.opt("availableSeats")?.takeUnless { it == JSONObject.NULL }
        val total = nonNegativeInt(rawTotal)
        if (rawTotal != null && total == null) return null
        val free = coaches.sumOf { it.seats.count { p -> p.state == EnrPlaceState.AVAILABLE } }
        if (total != null && total != free) return null
        if (matched.optBoolean("noSeats", false) && free > 0) return null
        EnrTrainMap(coaches, readAt)
    }.getOrNull()
}
