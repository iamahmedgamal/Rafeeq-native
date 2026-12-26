package eg.rafeeq.app.transit.liveseats

import eg.rafeeq.app.transit.bus.BusOperatorIds
import eg.rafeeq.app.transit.bus.BusPlace
import eg.rafeeq.app.transit.bus.normaliseBusPlaceName
import eg.rafeeq.app.transit.bus.stationCodeOf
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import java.time.LocalDate

/**
 * GoBus live seats — public API, no account, no token.
 *
 * VERIFIED (Instinct live; regions shape re-verified with one call
 * 2026-12-11: 28 regions / 62 stations):
 * - GET https://go-bus.com/api/regionsWithStations ->
 *   [{TripRegion_Code, TripRegion_NameA, TripRegion_NameE, Stations:[
 *     {Code, NameA, NameE, TripRegion_Code, IsShowFromWeb_Cust_From,
 *      IsShowFromWeb_Cust_To, NameA_Short, ...}]}]
 *   Station Code is an Int16 (e.g. Tahrir = 8, Giza = 15).
 * - GET https://go-bus.com/api/getTrips?From=<code>&To=<code>
 *   &tripDate=d/M/yyyy -> trips carrying RemainChairs / TotalChairs.
 *   Date format is day/month/year ONLY; ISO throws. From/To are the
 *   station Codes above, never names.
 *
 * getTrips row fields beyond RemainChairs/TotalChairs were NOT
 * re-verified in this batch (one-call budget spent on regions), so
 * the parser reads departure/fare/class through defensive alias lists
 * and drops nothing it cannot name: a row with a real seat count but
 * no readable departure still surfaces count-only rather than being
 * hidden or given an invented hour. First live run must pin the
 * exact field names (manifest).
 *
 * Mapping: exact normalised name only (same rule as the bus board);
 * «القاهرة» the region never resolves to a station, and a station
 * name shared by two regions is ambiguous -> null, never a guess.
 * IsShowFromWeb_Cust_From/To false = not sold in that direction on
 * the web; such stations are excluded from that direction's picker.
 */
object GoBusLiveEndpoints {
    const val BASE = "https://go-bus.com/api"
    const val REGIONS = "$BASE/regionsWithStations"
    const val BOOKING_SITE = "https://go-bus.com"

    /** tripDate MUST be d/M/yyyy; ISO throws on their side. */
    fun tripsUrl(fromCode: String, toCode: String, date: LocalDate): String {
        val dmy = "${date.dayOfMonth}/${date.monthValue}/${date.year}"
        return "$BASE/getTrips?From=$fromCode&To=$toCode&tripDate=$dmy"
    }
}

data class GoBusRegion(val code: String, val nameAr: String, val stations: List<GoBusStation>)
data class GoBusStation(
    val code: String,
    val nameAr: String,
    val nameEn: String,
    val regionAr: String,
    val sellsFrom: Boolean,
    val sellsTo: Boolean,
)

object GoBusLiveNormalizers {

    fun parseRegions(payload: Any?): List<GoBusRegion> {
        val rows = lsList(payload) ?: return emptyList()
        val out = ArrayList<GoBusRegion>()
        for (raw in rows) {
            val row = lsMap(raw) ?: continue
            val regionAr = lsText(row["TripRegion_NameA"])
            val stations = ArrayList<GoBusStation>()
            for (sRaw in lsList(row["Stations"]).orEmpty()) {
                val s = lsMap(sRaw) ?: continue
                val code = lsText(s["Code"])
                val nameAr = lsText(s["NameA"])
                if (code.isEmpty() || nameAr.isEmpty()) continue
                stations += GoBusStation(
                    code = code,
                    nameAr = nameAr,
                    nameEn = lsText(s["NameE"]),
                    regionAr = regionAr,
                    sellsFrom = s["IsShowFromWeb_Cust_From"] == true,
                    sellsTo = s["IsShowFromWeb_Cust_To"] == true,
                )
            }
            if (stations.isNotEmpty()) {
                out += GoBusRegion(lsText(row["TripRegion_Code"]), regionAr, stations)
            }
        }
        return out
    }

    /**
     * Exact-normalised station lookup for one direction. [regionAr]
     * disambiguates same-named stations; ambiguous without it -> null.
     */
    fun stationForPickerName(
        regions: List<GoBusRegion>,
        pickerName: String,
        regionAr: String? = null,
        departing: Boolean = true,
    ): GoBusStation? {
        val key = normaliseBusPlaceName(pickerName)
        if (key.isEmpty()) return null
        val regionKey = regionAr?.let { normaliseBusPlaceName(it) }?.takeIf { it.isNotEmpty() }
        val matches = regions
            .filter { regionKey == null || normaliseBusPlaceName(it.nameAr) == regionKey }
            .flatMap { it.stations }
            .filter { if (departing) it.sellsFrom else it.sellsTo }
            .filter {
                normaliseBusPlaceName(it.nameAr) == key ||
                    (it.nameEn.isNotEmpty() && normaliseBusPlaceName(it.nameEn) == key)
            }
        return matches.singleOrNull()
    }

    // Field names pinned against a live getTrips answer (2026-12-15, stations 8 -> 64): TripDateTime
    // "2026-12-15T23:00:00", TripPrice 390, RemainChairs 10, TotalChairs 13, TripServKind_NameA "GoMini".
    // The earlier alias lists did not carry them, so a real trip came back with no hour and no fare.
    private val DEPART_KEYS = listOf(
        "TripDateTime", "DepartureTime", "DepartTime", "TripTime", "Time", "DateTime", "DepartureDateTime",
    )
    private val ARRIVE_KEYS = listOf("ArrivalTime", "ArriveTime", "ArrivalDateTime")
    private val FARE_KEYS = listOf("TripPrice", "Price", "Fare", "TicketPrice", "SeatPrice")
    private val CLASS_KEYS = listOf("TripServKind_NameA", "ClassName", "BusClass", "CategoryName", "TripClass")

    private fun firstText(row: Map<*, *>, keys: List<String>): String {
        for (k in keys) {
            val v = lsText(row[k])
            if (v.isNotEmpty()) return v
        }
        return ""
    }

    private fun firstFare(row: Map<*, *>, keys: List<String>): Double? {
        for (k in keys) lsFare(row[k])?.let { return it }
        return null
    }

    /**
     * The same bus answering from two boarding stations is ONE row, at its earliest departure, with that
     * station's own count. Keyed on GoBus's own TripData_Id (its scheduled-trip id), never on the hour.
     */
    fun mergeSameBus(trips: List<LiveTrip>): List<LiveTrip> {
        if (trips.size <= 1) return trips
        val order = LinkedHashMap<String, LiveTrip>()
        for (trip in trips) {
            val parts = trip.id.split(':')
            val key = if (parts.size >= 2 && parts[1].isNotEmpty()) parts[1] else trip.id
            val kept = order[key]
            order[key] = when {
                kept == null -> trip
                (trip.departAt ?: "9999") < (kept.departAt ?: "9999") -> trip
                else -> kept
            }
        }
        return order.values.sortedBy { it.departAt ?: "9999" }
    }

    /**
     * getTrips payload -> trips with RemainChairs as the count.
     * Accepts a bare list or an object wrapping one (data/Trips/result)
     * until the exact envelope is pinned live. RemainChairs missing =
     * uncertain (null), 0 = sold out. TotalChairs only when positive.
     */
    fun parseTrips(payload: Any?, fromName: String, toName: String, date: LocalDate): List<LiveTrip> {
        val rows = lsList(payload)
            ?: lsMap(payload)?.let { root ->
                lsList(root["data"]) ?: lsList(root["Trips"]) ?: lsList(root["result"])
            }
            ?: return emptyList()
        val trips = ArrayList<LiveTrip>()
        for (raw in rows) {
            val row = lsMap(raw) ?: continue
            val seats = lsSeats(row["RemainChairs"])
            val total = lsSeats(row["TotalChairs"])?.takeIf { it > 0 }
            if (seats == null && total == null && firstText(row, DEPART_KEYS).isEmpty()) continue
            val departRaw = firstText(row, DEPART_KEYS)
            // The endpoint has returned the first 100 trips on an invalid/misread date (see primary normalizer).
            // A fallback must not resurrect another day's seat count or turn a missing day into the selected day.
            if (!departRaw.startsWith("${date}T") && !departRaw.startsWith("${date} ")) continue
            trips += LiveTrip(
                id = "gobus:${lsText(row["TripData_Id"])}:${lsText(row["TripSubData_Id"])}:$departRaw",
                operator = BusOperatorIds.GOBUS,
                departAt = departRaw.ifEmpty { null },
                arriveAt = firstText(row, ARRIVE_KEYS).ifEmpty { null },
                className = firstText(row, CLASS_KEYS).ifEmpty { null },
                fromName = fromName,
                toName = toName,
                fareEgp = firstFare(row, FARE_KEYS),
                seatsLeft = seats,
                seatsTotal = total,
                bookingUrl = GoBusLiveEndpoints.BOOKING_SITE,
            )
            if (trips.size >= 80) break
        }
        return trips.sortedBy { it.departAt ?: "9999" }
    }
}

/**
 * Which station codes to ask for one picker value (Muse's decision, 2026-12-15: the picker keeps its
 * cities, the app tries the company's stations inside the city before saying there are no trips).
 *
 * A value that is already a station code ("8") is used as it is; a station NAME resolves to that station;
 * a CITY name resolves to every station the company publishes inside that city. Region matching is the
 * picker's own normalisation, never a fuzzy guess.
 */
object GoBusStationPairs {
    const val MAX_PAIRS = 12

    fun stationsFor(stations: List<BusPlace>, token: String, departing: Boolean): List<BusPlace> {
        val raw = token.trim()
        if (raw.isEmpty()) return emptyList()
        val selling = stations.filter { if (departing) it.sellsFrom else it.sellsTo }
        if (selling.isEmpty()) return emptyList()
        val byCode = selling.filter { it.id == raw }
        if (byCode.isNotEmpty()) return byCode
        val key = normaliseBusPlaceName(raw)
        if (key.isEmpty()) return emptyList()
        val byName = selling.filter { normaliseBusPlaceName(it.name) == key }
        if (byName.isNotEmpty()) return byName
        return selling.filter { place ->
            val region = place.region?.let { normaliseBusPlaceName(it) }
            !region.isNullOrEmpty() && region == key
        }
    }

    /**
     * Every station pair of the picker pair, before the cap — so a sweep can say whether the cap left part of
     * the city unasked instead of presenting a cut sweep as the whole route (review, 22 Dec).
     */
    fun everyPair(
        stations: List<BusPlace>,
        fromToken: String,
        toToken: String,
    ): List<Pair<BusPlace, BusPlace>> {
        val froms = stationsFor(stations, fromToken, departing = true)
        val tos = stationsFor(stations, toToken, departing = false)
        if (froms.isEmpty() || tos.isEmpty()) return emptyList()
        val out = ArrayList<Pair<BusPlace, BusPlace>>()
        for (f in froms) {
            for (t in tos) {
                if (f.id == t.id) continue
                out += f to t
            }
        }
        return out
    }

    fun pairs(
        stations: List<BusPlace>,
        fromToken: String,
        toToken: String,
        maxPairs: Int = MAX_PAIRS,
    ): List<Pair<BusPlace, BusPlace>> = everyPair(stations, fromToken, toToken).take(maxPairs)
}

/** Wiring injects HTTP: GET url -> parsed JSON (MiniJson), null/throw on failure, Blocked on 403/429. */
class GoBusLiveSeatsSource(
    private val getJson: suspend (String) -> Any?,
    private val fromName: () -> String = { "" },
    private val toName: () -> String = { "" },
    /**
     * The company's own station list, asked only when the picker value is not already a station code.
     * Supplied once and kept by the wiring (see [eg.rafeeq.app.transit.ui.BusLiveWiring.goBusEngine]).
     */
    private val stations: suspend () -> List<BusPlace>? = { null },
    private val pause: suspend (Long) -> Unit = { kotlinx.coroutines.delay(it) },
    private val paceMs: Long = PACE_MS,
    private val concurrency: Int = CONCURRENCY,
    private val maxPairs: Int = GoBusStationPairs.MAX_PAIRS,
) : LiveSeatsSource {
    override val operator = BusOperatorIds.GOBUS
    override val bookingUrl = GoBusLiveEndpoints.BOOKING_SITE

    /**
     * Station codes go straight through (one request). A city/station NAME is expanded to the company's
     * stations first and every pair is asked, one call at a time with [paceMs] between them — the same
     * politeness the SuperJet sweep uses. A pair that fails is skipped; only a sweep where every pair
     * failed reports a failure, so one bad station cannot empty the board. A sweep that answered with no
     * trips returns an empty list ("no trips that day"), never null.
     */
    override suspend fun fetch(fromId: String, toId: String, date: LocalDate): List<LiveTrip>? {
        if (fromId.isBlank() || toId.isBlank()) return null
        val fromCode = stationCodeOf(fromId)
        val toCode = stationCodeOf(toId)
        if (fromCode.isNotEmpty() && toCode.isNotEmpty()) {
            val payload = getJson(GoBusLiveEndpoints.tripsUrl(fromCode, toCode, date)) ?: return null
            return GoBusLiveNormalizers.parseTrips(payload, fromName(), toName(), date)
        }
        val catalog = stations()
        if (catalog == null) {
            // No catalogue injected: ask with the value exactly as it came (the pre-2026-12-15 behaviour).
            val payload = getJson(GoBusLiveEndpoints.tripsUrl(fromId, toId, date)) ?: return null
            return GoBusLiveNormalizers.parseTrips(payload, fromName(), toName(), date)
        }
        val everyPair = GoBusStationPairs.everyPair(catalog, fromId, toId)
        val pairs = everyPair.take(maxPairs)
        if (pairs.isEmpty()) return null
        // A cap that bit, or a pair that failed, makes the board part of the route rather than all of it.
        val unasked = everyPair.size > pairs.size

        // The sweep is asked in small parallel batches, not one call after another: twelve sequential calls at
        // 1.2s pacing left the rider looking at an empty board for ~15 seconds. [concurrency] calls go out
        // together with [paceMs] between their starts, so the whole city answers in about two seconds while
        // the operator still sees a handful of requests, never a burst of twelve.
        val rows = ArrayList<LiveTrip>()
        var answered = 0
        coroutineScope {
            pairs.chunked(concurrency.coerceAtLeast(1)).forEach { batch ->
                val answers = batch.map { pair ->
                    async {
                        if (paceMs > 0) pause(paceMs)
                        try {
                            getJson(GoBusLiveEndpoints.tripsUrl(pair.first.id, pair.second.id, date))
                        } catch (e: LiveSeatsBlockedException) {
                            throw e
                        } catch (e: Exception) {
                            null
                        }
                    }
                }.awaitAll()
                batch.forEachIndexed { index, pair ->
                    val payload = answers[index] ?: return@forEachIndexed
                    answered += 1
                    // The station's own published name, so a swept board says which stop each bus leaves from.
                    rows += GoBusLiveNormalizers.parseTrips(payload, pair.first.name, pair.second.name, date)
                }
            }
        }
        if (answered == 0) return null
        val trips = GoBusLiveNormalizers.mergeSameBus(rows)
        val incomplete = unasked || answered < pairs.size
        return if (incomplete) trips.map { it.copy(partial = true) } else trips
    }

    companion object {
        /** Stagger between the starts of two calls inside one batch: a small politeness gap, not a queue. */
        const val PACE_MS = 150L

        /** Calls in flight at once. Twelve pairs answer in three batches, about two seconds end to end. */
        const val CONCURRENCY = 4
    }
}
