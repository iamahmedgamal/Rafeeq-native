package eg.rafeeq.app.transit.bus

import eg.rafeeq.trains.BusAvailability
import java.time.LocalDate

/**
 * Intercity-bus models — direct-from-device live board (GoBus + High Jet)
 * plus honest handoffs for the operators with no public API.
 *
 * Sources of truth (do not re-derive from memory):
 * - Endpoints + shapes: React `server/_liveBus.js` (release-candidate
 *   162406f7), ported as-is in [BusNormalizers]. The live checks behind the
 *   port are in the task handoff (travel date 2026-12-11, no auth, no key).
 * - Availability truth (Instinct, 2026-12-09, applied as-is — same rule as
 *   trains): a count of 0 means really sold out; a trip MISSING from the
 *   answer means "uncertain", never sold out; seat counts are NEVER cached.
 * - Ahmed's sources rule (2026-12-09 19:40 EET): no source name, URL or
 *   "last read" line on any screen. Provenance travels in the data layer
 *   ([BusRepository.lastReads]) for Profile > «مصادر المعلومات» only
 *   ([BusSources]). The ONE exception, per Instinct answer 4, is the
 *   price-date line under a price card (source date + our reading date, or
 *   "غير مذكور" when the source states no date) — rendered only for the
 *   bundled-snapshot fallback rows, which carry both dates.
 *
 * Provider seam: SuperJet and Blue Bus went LIVE via the Distribusion
 * white-label search (research handover 2026-12-10, verified live the
 * same night — see DistribusionApi.kt). The only handoffs left are
 * White Bus and the public-sector companies. If Distribusion ever
 * gates the endpoint (401/403), those two providers fall back to
 * their handoff cards — that fallback is built into the repository,
 * not bolted on. Booking/payment itself stays a deep-link to the
 * operator's own site, out of scope.
 * (No key, no token, no secret anywhere here: the retailerPartnerNumber
 * is a public permanent retailer id, not a credential.)
 */

/** Live operator (read straight from the company's own API) or handoff (book on the company's site). */
enum class BusOperatorKind { LIVE, HANDOFF }

object BusOperatorIds {
    const val GOBUS = "gobus"
    const val HIGHJET = "highjet"
    const val SUPERJET = "superjet"
    const val BLUEBUS = "bluebus"
    const val WHITEBUS = "whitebus"
    const val PUBLIC_SECTOR = "public-sector"
}

/**
 * One operator as the board knows it. For a HANDOFF operator [bookingUrl]
 * is the company's own booking site and [handoffReasonAr] is the honest
 * reason the app shows no live numbers for it — never a made-up count.
 * [dialNumber] is set only for the public-sector entry (tel:5900).
 */
data class BusOperatorDescriptor(
    val id: String,
    val nameAr: String,
    val kind: BusOperatorKind,
    /** The company's own site (booking page for handoffs, home page for live operators). Null when the operator has no booking site (public-sector: phone only). */
    val siteUrl: String?,
    /** Booking deep-link for a handoff operator; live operators build theirs per trip (see BusApi). */
    val bookingUrl: String? = null,
    val handoffReasonAr: String? = null,
    val dialNumber: String? = null,
)

/** One place (station / stop) the operator itself publishes. Read LIVE every time — never hard-coded. */
data class BusPlace(
    val id: String,          // operator's own code, as a string ("8", "18", "EGCAI", …)
    val name: String,        // operator's own Arabic name (English fallback when it publishes none)
    val region: String?,     // GoBus region grouping; null for High Jet stops and Distribusion cities
    val operator: String,
    /** Port of the JS `sells` flag: the operator shows this place on the web at all. */
    val sells: Boolean,
    /** The two flags the JS normalizer merges into [sells], kept separate so pickers can filter per direction. */
    val sellsFrom: Boolean,
    val sellsTo: Boolean,
    /** Distribusion stations only: the operator's own English station name, street address, coordinates, city code. */
    val nameEn: String? = null,
    val address: String? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val cityCode: String? = null,
)

/** One stop of a High Jet route, in the order the operator publishes it. No times: the operator publishes none. */
data class BusRouteStop(
    val name: String,
    val canBoard: Boolean,
    val canAlight: Boolean,
)

data class BusRoute(
    val id: Long?,
    val name: String,
    val stops: List<BusRouteStop>,
    val operator: String,
)

/** Live trip, or a bundled-snapshot row ([originKind] == SNAPSHOT). */
enum class BusTripOrigin { LIVE, SNAPSHOT }

data class BusTrip(
    val id: String,                 // "gobus:<TripData_Id>:<TripSubData_Id>" / "highjet:<id>" / "snapshot:<row id>"
    val operator: String,
    /** GoBus seat-map keys; null for High Jet (no seat map) and for snapshot rows. */
    val tripDataId: Long? = null,
    val tripSubDataId: Long? = null,
    val routeId: Long? = null,      // High Jet route, when the operator carries one
    /** "yyyy-MM-ddTHH:mm" wall clock. Null when the row publishes no departure time (see [snapshotDepartAt]). */
    val departAt: String? = null,
    val arriveAt: String? = null,
    val durationMin: Int? = null,
    /** Operator's own class name. ALWAYS null for High Jet: it publishes no class name — never guessed. */
    val className: String? = null,
    val fromName: String,
    val toName: String,
    /** Live: the operator's exact fare. Snapshot: the lowest price seen that day — a starting price, never a fixed fare. */
    val fareEgp: Double? = null,
    val fareRoundTripEgp: Double? = null,
    /** Seats remaining the operator returned for THIS trip/sector/date. Null = the operator did not carry a count. */
    val seatsLeft: Int? = null,
    val seatsTotal: Int? = null,
    val bookable: Boolean,
    /** Distribusion only: `booked_out` from the connection — true = really sold out, false = available. Null for GoBus/HighJet/snapshot (their availability comes from the seat count). */
    val bookedOut: Boolean? = null,
    /** Distribusion only: the cheapest fare class code (`cheapest_fare_class_code`, e.g. "FARE-1"). */
    val fareClassCode: String? = null,
    val originKind: BusTripOrigin = BusTripOrigin.LIVE,
    /** Snapshot rows only: the day the sample covers + the day it was read (Instinct answer 4). */
    val snapshotTravelDate: String? = null,
    val snapshotFetchedAt: String? = null,
    /** Snapshot rows only: the dated starting-price line, worded by RoutePrice (never invented). */
    val priceNoteAr: String? = null,
    /**
     * Departure/arrival station coordinates + street address, ONLY when
     * the operator publishes them on the trip answer itself (Distribusion
     * included[] station records). Null for GoBus/HighJet/snapshot: the
     * screen then offers Maps by station-name search, never a claimed pin.
     */
    val fromLatitude: Double? = null,
    val fromLongitude: Double? = null,
    val toLatitude: Double? = null,
    val toLongitude: Double? = null,
    val fromAddress: String? = null,
    val toAddress: String? = null,
) {
    /** "HH:mm" departure, or null when the row published no departure time. */
    fun departHhMm(): String? = departAt?.takeIf { it.length >= 16 }?.substring(11, 16)
    /** "HH:mm" arrival, or null. */
    fun arriveHhMm(): String? = arriveAt?.takeIf { it.length >= 16 }?.substring(11, 16)
    /** True when the arrival falls on the day after the departure (labelled "(اليوم التالي)" on the card). */
    fun arrivesNextDay(): Boolean {
        val d = departAt?.take(10) ?: return false
        val a = arriveAt?.take(10) ?: return false
        return a > d
    }
}

/**
 * A seat's state, as the operator's own answer supports it.
 *
 * GoBus publishes no legend for its `Status` field, so the reservation id decides first: a seat that carries a
 * reservation id is taken whatever its status says. With no reservation, `Status 0` is free to book online and
 * `Status 3` is free but not sold online. Everything else is unknown, and an unknown seat is never counted as
 * free and never selectable.
 *
 * Measured on 45 live trips (8 routes, two dates, 22 Dec): `Status 2` always carried a reservation id (305 seats),
 * `Status 1` appeared on two seats and both carried one, and `Status 3` came both ways — 16 seats with no
 * reservation on one trip, and reserved seats on another. That is why the state is read from `ResID`, not `Status`.
 */
enum class BusSeatState {
    /** Free and sold online: selectable. */
    FREE,
    /** A reservation id is on it: not selectable. */
    TAKEN,
    /** Free but the operator does not sell it online: shown, not selectable. */
    OFFLINE,
    /** A status this build has no evidence for: shown as «مش معروض», never counted, never selectable. */
    UNKNOWN,
}

/**
 * One seat on a GoBus seat map, drawn where the operator draws it.
 *
 * [posX]/[posY] are the operator's own drawing coordinates — the map is drawn from them, never from a grid, because
 * the buses differ (2+1, 2+2, a toilet/door/TV block in the middle leaves a hole) and a grid would put seats where
 * the bus has none.
 */
data class BusSeat(
    val no: Int,
    val row: Int?,
    val col: Int?,
    val priceEgp: Double?,
    val state: BusSeatState,
    val posX: Int? = null,
    val posY: Int? = null,
    val status: Int? = null,
) {
    /** Only a free, online seat can be chosen. */
    val selectable: Boolean get() = state == BusSeatState.FREE
}

data class BusSeatMap(
    val seats: List<BusSeat>,
    val total: Int,
    /** Free and sold online. */
    val free: Int,
    val taken: Int,
    /** Free but not sold online. */
    val offline: Int,
    val unknown: Int,
    val readAtMillis: Long,
    val sourceUrl: String,
) {
    /** Free in the operator's own sense: bookable online plus the ones it does not list online. */
    val available: Int get() = free + offline

    val minX: Int? get() = seats.mapNotNull { it.posX }.minOrNull()
    val maxX: Int? get() = seats.mapNotNull { it.posX }.maxOrNull()
    val minY: Int? get() = seats.mapNotNull { it.posY }.minOrNull()
    val maxY: Int? get() = seats.mapNotNull { it.posY }.maxOrNull()

    /** True when the operator's answer carries the coordinates the map needs. Without them there is no map. */
    val drawable: Boolean
        get() = seats.isNotEmpty() && seats.size == total &&
            seats.map { it.no }.distinct().size == total &&
            seats.all { it.posX != null && it.posX in -1_000_000..1_000_000 &&
                it.posY != null && it.posY in -1_000_000..1_000_000 } &&
            seats.map { it.posX to it.posY }.distinct().size == seats.size &&
            (minX ?: 0) < (maxX ?: 0) && (minY ?: 0) <= (maxY ?: 0)

    /** The read is only valid for this provider's exact trip/sub-trip, not another duty or bus class. */
    fun isForTrip(trip: BusTrip): Boolean = trip.operator == BusOperatorIds.GOBUS &&
        trip.originKind == BusTripOrigin.LIVE && trip.tripDataId != null && trip.tripSubDataId != null &&
        sourceUrl == BusEndpoints.gobusSeatsUrl(trip.tripDataId.toString(), trip.tripSubDataId.toString())

    fun isCurrent(nowMillis: Long): Boolean =
        nowMillis >= readAtMillis && nowMillis - readAtMillis < 120_000L

    /**
     * The distance between two rows of seats in the operator's own units. Read from the answer rather than assumed:
     * GoBus steps 40 units down and 60 across, and the two are not equal, which is exactly why a fixed 48dp seat
     * overlaps its neighbour on a 360dp screen (measured: 41.3dp of room for a 48dp seat at 360, 34.7dp at 320).
     */
    val rowStep: Int
        get() = seats.mapNotNull { it.posY }.distinct().sorted()
            .zipWithNext { a, b -> b - a }.filter { it > 0 }.minOrNull() ?: 40
}

/** Where one seat lands: its own size, the dp per source unit, the room between rows, and the touch target. */
data class SeatGeometry(
    val seatDp: Float,
    val scaleDpPerUnit: Float,
    val rowPitchDp: Float,
    val touchDp: Float,
)

/**
 * Sizes the seats from the operator's own pitch instead of assuming a 48dp seat fits.
 *
 * A seat is only as big as the room between two rows allows, minus a hairline gap; the touch target stays at least
 * as large as the row allows, up to 44dp, and the visual seat is centred inside it. On the real map (40 units
 * between rows, 240 across) this gives 48dp at 412 wide, about 43.5dp at 360 and about 37.7dp at 320 - where a fixed
 * 48dp seat overlapped its neighbour by 28% (main, 22 Dec).
 */
fun seatGeometry(
    widthDp: Float,
    colSpanUnits: Int,
    rowStepUnits: Int,
    gapDp: Float = 4f,
    maxSeatDp: Float = 48f,
    minSeatDp: Float = 26f,
): SeatGeometry {
    val cols = colSpanUnits.coerceAtLeast(1)
    val rows = rowStepUnits.coerceAtLeast(1)
    var seat = maxSeatDp
    var scale = (widthDp - 32f - seat) / cols
    repeat(6) {
        scale = (widthDp - 32f - seat) / cols
        val fitted = (scale * rows - gapDp).coerceIn(minSeatDp, maxSeatDp)
        val settled = kotlin.math.abs(fitted - seat) < 0.05f
        seat = fitted
        if (settled) return@repeat
    }
    scale = (widthDp - 32f - seat) / cols
    val pitch = scale * rows
    return SeatGeometry(
        seatDp = seat,
        scaleDpPerUnit = scale,
        rowPitchDp = pitch,
        touchDp = minOf(44f, pitch),
    )
}

/**
 * The number to print above the grid: the operator's own [remainChairs], and only while the grid agrees with it.
 *
 * No count rule reproduces `RemainChairs` on every trip — measured on 45 live trips, the best one (free plus
 * offline, without the driver row) still disagreed on 4, one of them by four seats. So the grid is the fact and the
 * number is an extra: it appears only when the two agree, and otherwise there is no number at all rather than a
 * number the screen invented (main, 22 Dec).
 */
fun honestSeatCount(remainChairs: Int?, map: BusSeatMap?): Int? =
    if (map != null && map.unknown == 0 && remainChairs != null && remainChairs >= 0 && remainChairs == map.available) remainChairs else null

/** Availability of one bus trip — the same three states as trains, and the same rule: missing ≠ sold out. */
fun BusTrip.availability(): BusAvailability = when {
    // Distribusion: booked_out is the verdict. SuperJet's connection total is always null, so a false
    // booked_out means Available with NO count — the count is never invented (see DistribusionNormalizers).
    bookedOut == true -> BusAvailability.SoldOut
    bookedOut == false && seatsLeft == null -> BusAvailability.Available(null)
    seatsLeft != null -> if (seatsLeft == 0) BusAvailability.SoldOut else BusAvailability.Available(seatsLeft)
    else -> BusAvailability.Uncertain("no seat count in the answer")
}

// ── Validation — port of the guards at the top of server/_liveBus.js ─────────

private val ISO_DATE_REGEX = Regex("^\\d{4}-\\d{2}-\\d{2}$")
private val STATION_CODE_REGEX = Regex("^\\d{1,6}$")
private val TRIP_ID_REGEX = Regex("^\\d{1,12}$")

private val HHMM_REGEX = Regex("^([01]\\d|2[0-3]):[0-5]\\d$")

/**
 * A snapshot row's own departure time, placed on that row's travel date: `earliestDeparture` ("HH:MM") becomes
 * `yyyy-MM-ddTHH:MM`, the shape [BusTrip.departHhMm] reads. Null when the row publishes no time, when the time is
 * not a real clock time, or when the travel date is not a real date — a row without a time keeps `departAt == null`
 * and the card says the time is not stated. A time is never invented and a date is never paired with a blank time.
 */
fun snapshotDepartAt(earliestDeparture: Any?, travelDate: String?): String? {
    val time = (earliestDeparture as? String)?.trim() ?: return null
    if (!HHMM_REGEX.matches(time)) return null
    if (!isIsoDate(travelDate)) return null
    return travelDate + "T" + time
}

/** Strict ISO date (real calendar date, not just the shape). */
fun isIsoDate(value: String?): Boolean {
    if (value == null || !ISO_DATE_REGEX.matches(value)) return false
    return runCatching { LocalDate.parse(value).toString() == value }.getOrDefault(false)
}

/** A station code is 1–6 digits, as a string. Empty / anything else is rejected BEFORE any request. */
fun stationCodeOf(value: Any?): String {
    val s = jsString(value).trim()
    return if (STATION_CODE_REGEX.matches(s)) s else ""
}

/** A GoBus trip id is 1–12 digits (longer than a station code — its own check, as in the JS). */
fun tripIdOf(value: Any?): String {
    val s = jsString(value).trim()
    return if (TRIP_ID_REGEX.matches(s)) s else ""
}

/** "2026-12-11" → "11/12/2026" (the GoBus tripDate shape). "" when the date is not ISO. */
fun dmyOf(iso: String?): String =
    if (isIsoDate(iso)) "${iso!!.substring(8, 10)}/${iso.substring(5, 7)}/${iso.substring(0, 4)}" else ""

/** JS `String(value ?? '')` for a MiniJson value (numbers print without a fraction when integral). */
fun jsString(value: Any?): String = when (value) {
    null -> ""
    is Double -> if (value == kotlin.math.floor(value) && kotlin.math.abs(value) < 1e15) value.toLong().toString() else value.toString()
    else -> value.toString()
}

/** JS `String(value ?? '').trim()`, with missing keys reading as "" (never "null"/"undefined" on screen). */
fun jsText(value: Any?): String = jsString(value).trim()

/** The raw id text JS template interpolation would print ("undefined" when the key is missing). Kept for trip ids only. */
fun jsRawId(value: Any?): String = when (value) {
    null -> "undefined"
    is Double -> if (value == kotlin.math.floor(value) && kotlin.math.abs(value) < 1e15) value.toLong().toString() else value.toString()
    else -> value.toString()
}
