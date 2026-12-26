package eg.rafeeq.app.transit.bus

import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.abs
import kotlin.math.floor

/**
 * Port of the five normalizers in React `server/_liveBus.js`
 * (release-candidate 162406f7) — as-is, over MiniJson-parsed values
 * (Map / List / Double / Boolean / String / null), so the port is pure
 * and unit-testable on plain JVM with no Android dependency.
 *
 * Fidelity notes (where Kotlin has no JS idiom, the JS behaviour is
 * spelled out, not silently changed):
 * - JS `Number.isSafeInteger(x)` = [safeInt]/[safeLong]: an integral
 *   Double inside the safe range. A non-integral or out-of-range number
 *   is treated exactly as JS treats a non-integer: the field is null.
 * - JS `positiveEgp` accepts a numeric string ("400") as well as a
 *   number; the port does the same. A fare is a positive integer or it
 *   is nothing at all — never 0, never negative, never rounded into
 *   existence.
 * - JS `addMinutes` does wall-clock arithmetic in UTC so no zone or DST
 *   rule can move it; the port uses [LocalDateTime] (no zone at all),
 *   which is the same arithmetic on "yyyy-MM-ddTHH:mm:ss" strings.
 * - `normalizeGoBusPlaces` keeps the JS `sells` flag (either direction's
 *   "show on the web" flag) AND the two separate flags as [BusPlace.sellsFrom]
 *   / [BusPlace.sellsTo], because the pickers filter per direction and
 *   the merged flag alone cannot do that. No behaviour of the JS
 *   normalizer changes: `sells` is still `sellsFrom || sellsTo`.
 * - High Jet `fare_bands` / `seat_category_adjustments` from the live
 *   answer are NOT used by the JS normalizer (base_price only) and are
 *   not used here either: the operator publishes no class name for a
 *   trip, so [BusTrip.className] stays null instead of being guessed
 *   from a surcharge name.
 * - GoBus seat rows: SeatNo 0 is the driver's seat and is skipped, so
 *   the map never overstates the bus by one. A seat is taken only when
 *   the answer carries a reservation id for it, free only when it
 *   carries none and the status is zero, unknown otherwise — an unknown
 *   seat is never counted as free.
 */

/** Port of MAX_TRIPS in _liveBus.js. */
const val BUS_MAX_TRIPS = 200

@Suppress("UNCHECKED_CAST")
internal fun asMap(v: Any?): Map<String, Any?>? = v as? Map<String, Any?>

@Suppress("UNCHECKED_CAST")
internal fun asList(v: Any?): List<Any?>? = v as? List<Any?>

internal fun safeLong(v: Any?): Long? {
    val d = when (v) {
        is Double -> v
        is String -> v.trim().toDoubleOrNull()
        else -> null
    } ?: return null
    if (d != floor(d) || abs(d) > 9007199254740991.0) return null
    return d.toLong()
}

internal fun safeInt(v: Any?): Int? {
    val n = safeLong(v) ?: return null
    return if (n in Int.MIN_VALUE..Int.MAX_VALUE) n.toInt() else null
}

/** A fare is a positive integer or nothing at all (JS `positiveEgp`). */
internal fun positiveEgp(value: Any?): Double? {
    val n = when (value) {
        is Double -> value
        is String -> value.trim().let { if (it.isEmpty()) return null else it.toDoubleOrNull() ?: return null }
        is Boolean -> if (value) 1.0 else 0.0
        else -> return null
    }
    if (n.isNaN() || n.isInfinite() || n != floor(n) || n <= 0 || abs(n) > 9007199254740991.0) return null
    return n
}

/** A seat count is a non-negative integer or nothing at all (JS `seatsOrNull`). */
internal fun seatsOrNull(value: Any?): Int? {
    val n = safeInt(value) ?: return null
    return if (n >= 0) n else null
}

private val WALL_CLOCK = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss")

/** JS `addMinutes`: wall-clock + minutes, "yyyy-MM-ddTHH:mm:ss" out, null on bad input. */
internal fun addMinutes(wallClock: String?, minutes: Int?): String? {
    if (wallClock.isNullOrEmpty() || minutes == null || minutes <= 0) return null
    return runCatching {
        LocalDateTime.parse(wallClock, WALL_CLOCK).plusMinutes(minutes.toLong()).format(WALL_CLOCK)
    }.getOrNull()
}

private fun minutesOf(hhmmss: String): Int? {
    val parts = hhmmss.split(":")
    if (parts.size < 2) return null
    val h = parts[0].toIntOrNull() ?: return null
    val m = parts[1].toIntOrNull() ?: return null
    return h * 60 + m
}

internal fun minutesBetween(from: String?, to: String?): Int? {
    if (from.isNullOrEmpty() || to.isNullOrEmpty()) return null
    return runCatching {
        val a = LocalDateTime.parse(from, WALL_CLOCK)
        val b = LocalDateTime.parse(to, WALL_CLOCK)
        val diff = java.time.Duration.between(a, b).toMinutes().toInt()
        if (diff > 0) diff else null
    }.getOrNull()
}

private val HHMMSS = Regex("^\\d{2}:\\d{2}:\\d{2}$")

object BusNormalizers {

    /**
     * GoBus: an array of trips. Only the asked-for day survives, and a
     * trip with no usable departure time is dropped rather than printed
     * at a made-up hour. (The date trap: a tripDate the API does not
     * understand returns the first 100 trips instead of an error, so
     * this filter is the only thing standing between the user and the
     * wrong day's trips.)
     */
    fun normalizeGoBusTrips(payload: Any?, date: String): List<BusTrip> {
        val rows = asList(payload) ?: return emptyList()
        if (!isIsoDate(date)) return emptyList()
        val trips = ArrayList<BusTrip>()
        for (raw in rows) {
            val row = asMap(raw) ?: continue
            val departAt = (row["TripDateTime"] as? String)?.take(19) ?: ""
            if (!departAt.startsWith(date)) continue
            val durationMin = safeInt(row["TimeMinutes"])?.takeIf { it > 0 }
            trips += BusTrip(
                id = "gobus:${jsRawId(row["TripData_Id"])}:${jsRawId(row["TripSubData_Id"])}",
                operator = BusOperatorIds.GOBUS,
                tripDataId = safeLong(row["TripData_Id"]),
                tripSubDataId = safeLong(row["TripSubData_Id"]),
                departAt = departAt,
                arriveAt = addMinutes(departAt, durationMin),
                durationMin = durationMin,
                className = jsText(row["TripServKind_NameA"]).ifEmpty { jsText(row["TripServKind_NameE"]) }.takeIf { it.isNotEmpty() },
                fromName = jsText(row["TripOfficeFrom_NameA"]).ifEmpty { jsText(row["TripOfficeFrom_NameE"]) },
                toName = jsText(row["TripOfficeTo_NameA"]).ifEmpty { jsText(row["TripOfficeTo_NameE"]) },
                fareEgp = positiveEgp(row["TripPrice"]),
                fareRoundTripEgp = positiveEgp(row["TripPrice_GoCome"]),
                seatsLeft = seatsOrNull(row["RemainChairs"]),
                seatsTotal = seatsOrNull(row["TotalChairs"]),
                bookable = (row["CanRes"] as? Double) == 1.0,
            )
            if (trips.size >= BUS_MAX_TRIPS) break
        }
        return trips.sortedBy { it.departAt }
    }

    /**
     * High Jet: `{data:[...]}`. Its own trip_date is checked against the
     * asked-for day. The operator publishes no class name for a trip, so
     * className stays null instead of being guessed from the route or
     * from the seat-category surcharge names.
     */
    fun normalizeHighJetTrips(payload: Any?, date: String): List<BusTrip> {
        val rows = asList(asMap(payload)?.get("data")) ?: emptyList()
        if (!isIsoDate(date)) return emptyList()
        val trips = ArrayList<BusTrip>()
        for (raw in rows) {
            val row = asMap(raw) ?: continue
            val day = (row["trip_date"] as? String)?.take(10) ?: ""
            if (day != date) continue
            val departure = (row["departure_time"] as? String)?.take(8) ?: ""
            if (!HHMMSS.matches(departure)) continue
            val departAt = "${date}T$departure"
            val arrival = (row["arrival_time"] as? String)?.take(8) ?: ""
            // An arrival earlier than the departure is the next morning, not a negative trip.
            val arriveAt = if (HHMMSS.matches(arrival)) {
                if (arrival > departure) "${date}T$arrival"
                else {
                    val depMin = minutesOf(departure) ?: continue
                    val arrMin = minutesOf(arrival) ?: continue
                    addMinutes(departAt, 24 * 60 - depMin + arrMin)
                }
            } else null
            trips += BusTrip(
                id = "highjet:${jsRawId(row["id"])}",
                operator = BusOperatorIds.HIGHJET,
                routeId = safeLong(row["route_id"]),
                departAt = departAt,
                arriveAt = arriveAt,
                durationMin = minutesBetween(departAt, arriveAt),
                className = null,
                fromName = jsText(row["boarding_stop_name"]).ifEmpty { jsText(row["route_name"]) },
                toName = jsText(row["alighting_stop_name"]),
                fareEgp = positiveEgp(row["base_price"]),
                fareRoundTripEgp = positiveEgp(row["two_way_price"]),
                seatsLeft = seatsOrNull(row["available_seats"]),
                seatsTotal = null,
                bookable = jsText(row["status"]) == "scheduled",
            )
            if (trips.size >= BUS_MAX_TRIPS) break
        }
        return trips.sortedBy { it.departAt }
    }

    /**
     * GoBus places are its own stations, each under the region its site
     * groups it in, with the address the operator publishes. Nothing is
     * renamed into the app's own vocabulary.
     */
    fun normalizeGoBusPlaces(payload: Any?): List<BusPlace> {
        val regions = asList(payload) ?: return emptyList()
        val places = ArrayList<BusPlace>()
        for (rawRegion in regions) {
            val region = asMap(rawRegion) ?: continue
            val regionName = jsText(region["TripRegion_NameA"]).ifEmpty { jsText(region["TripRegion_NameE"]) }
            val stations = asList(region["Stations"]) ?: continue
            for (rawStation in stations) {
                val station = asMap(rawStation) ?: continue
                val id = stationCodeOf(station["Code"])
                if (id.isEmpty()) continue
                val fromSells = station["IsShowFromWeb_Cust_From"] == true
                val toSells = station["IsShowFromWeb_Cust_To"] == true
                places += BusPlace(
                    id = id,
                    name = jsText(station["NameA"]).ifEmpty { jsText(station["NameE"]) },
                    region = regionName.takeIf { it.isNotEmpty() },
                    operator = BusOperatorIds.GOBUS,
                    // Only the operator's own "show on the web" flag decides what it sells from here.
                    sells = fromSells || toSells,
                    sellsFrom = fromSells,
                    sellsTo = toSells,
                )
            }
        }
        return places
    }

    /**
     * High Jet places are its stops, and each route keeps the order it
     * published so the stations panel can show the route a trip runs on.
     * Times are absent because the operator publishes none.
     */
    fun normalizeHighJetNetwork(routesPayload: Any?, stopsPayload: Any?): Pair<List<BusPlace>, List<BusRoute>> {
        val routes = asList(asMap(routesPayload)?.get("data")) ?: emptyList()
        val stops = asList(asMap(stopsPayload)?.get("data")) ?: emptyList()
        val places = stops.mapNotNull { raw ->
            val stop = asMap(raw) ?: return@mapNotNull null
            val id = stationCodeOf(stop["stop_id"])
            val name = jsText(stop["stop_name"])
            if (id.isEmpty() || name.isEmpty()) null
            else BusPlace(id = id, name = name, region = null, operator = BusOperatorIds.HIGHJET, sells = true, sellsFrom = true, sellsTo = true)
        }
        val routeList = routes.mapNotNull { raw ->
            val route = asMap(raw) ?: return@mapNotNull null
            val id = safeLong(route["id"])
            val stopsOfRoute = (asList(route["stops"]) ?: emptyList())
                .mapNotNull { asMap(it) }
                .sortedBy { safeInt(it["sequence_order"]) ?: 0 }
                .map { stop ->
                    BusRouteStop(
                        name = jsText(stop["stop_name"]),
                        canBoard = stop["can_board"] == true,
                        canAlight = stop["can_alight"] == true,
                    )
                }
            if (id == null || stopsOfRoute.isEmpty()) null
            else BusRoute(id = id, name = jsText(route["name"]), stops = stopsOfRoute, operator = BusOperatorIds.HIGHJET)
        }
        return places to routeList
    }

    /**
     * GoBus's seat map for one trip: a row per seat with a number, the operator's own drawing coordinates, a price
     * and a reservation id. The operator publishes no legend for its Status field, so the state is read from the
     * reservation id first — a seat carrying one is taken whatever its status says — then from the status: 0 is free
     * and sold online, 3 is free but not sold online, anything else is unknown (see [BusSeatState]).
     *
     * An unknown seat is never counted as free, and a missing seat list is a failure rather than an empty bus. Seat
     * numbering starts at 1, and GoBus also sends a row 0 at grid 0/-1: that row is the front of the bus, not a seat
     * for sale, and counting it would overstate the bus by one.
     */
    fun normalizeGoBusSeats(payload: Any?): GoBusSeatCounts? {
        val rows = asList(payload) ?: return null
        if (rows.isEmpty()) return null
        val seats = ArrayList<BusSeat>()
        for (raw in rows) {
            val row = asMap(raw) ?: return null
            val seatNo = safeInt(row["SeatNo"]) ?: return null
            if (seatNo == 0) continue // documented non-seat front/driver marker
            if (seatNo < 0 || seats.any { it.no == seatNo }) return null
            val reservation = safeInt(row["ResID"])
            val status = safeInt(row["Status"])
            val state = when {
                reservation != null && reservation > 0 -> BusSeatState.TAKEN
                reservation == 0 && status == 0 -> BusSeatState.FREE
                reservation == 0 && status == 3 -> BusSeatState.OFFLINE
                else -> BusSeatState.UNKNOWN
            }
            seats += BusSeat(
                no = seatNo,
                row = safeInt(row["row"]),
                col = safeInt(row["col"]),
                priceEgp = positiveEgp(row["SeatPrice"]),
                state = state,
                posX = safeInt(row["PosX"]),
                posY = safeInt(row["PosY"]),
                status = status,
            )
        }
        if (seats.isEmpty()) return null
        val countOf = { state: BusSeatState -> seats.count { it.state == state } }
        // Pure counts only: the read time + source URL are attached by BusApi.readBusSeats, never invented here.
        return GoBusSeatCounts(
            seats = seats,
            total = seats.size,
            free = countOf(BusSeatState.FREE),
            taken = countOf(BusSeatState.TAKEN),
            offline = countOf(BusSeatState.OFFLINE),
            unknown = countOf(BusSeatState.UNKNOWN),
        )
    }
}

/** The pure result of [BusNormalizers.normalizeGoBusSeats]; BusApi wraps it into a [BusSeatMap] with read time + source. */
data class GoBusSeatCounts(
    val seats: List<BusSeat>,
    val total: Int,
    val free: Int,
    val taken: Int,
    val offline: Int,
    val unknown: Int,
)
