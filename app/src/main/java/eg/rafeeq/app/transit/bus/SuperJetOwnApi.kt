package eg.rafeeq.app.transit.bus

import java.time.Instant
import java.time.LocalDate

/**
 * SuperJet's OWN Laravel API (superjet-eg.com/api) — seat counts without
 * any account or token (Instinct verified 2026-12-11: /api/cities and
 * /api/booking/search-trips answer unauthenticated, search returns
 * `available_seats` per trip). This is SEPARATE from the Distribusion
 * white-label that powers the website search: Distribusion gives trips +
 * prices with total_seats_left always null for SuperJet; this API gives
 * the seat count. Three SuperJet classes only, no operator field — it
 * can only ever speak for SuperJet itself, never "seats per company".
 *
 * Verified shape (one read, 2026-12-11): GET /api/cities ->
 * {"status":true,"message":"","data":[{"id":19,"name":"القاهرة",
 * "stations":[{"id":1,"name":"المطار"},…],"image":…}, …]}
 *
 * UNVERIFIED (flagged, do not trust silently): search-trips parameter
 * names and row field names beyond `available_seats`. The parser below
 * reads the documented field plus the obvious Laravel spellings for
 * time/price/class/station and drops rows it cannot place in time —
 * it never invents a time, price, class or count. First live run must
 * diff one real answer against [parseSearchTrips] and pin the names.
 *
 * Truth rules (unchanged): available_seats == 0 = really sold out;
 * a trip missing from this answer = uncertain, never sold out; no
 * count is ever invented. Rate discipline per aggregator design:
 * one request per 5s to this host, single-flight, 15-minute cache
 * labelled live, older cache labelled stale with its age, explicit
 * block (403/429/captcha shape) = stop and fall back to link-only.
 */

object SuperJetOwnEndpoints {
    const val BASE = "https://superjet-eg.com/api"
    const val CITIES = "$BASE/cities"
    const val SEARCH_TRIPS = "$BASE/booking/search-trips"
    const val BOOKING_SITE = "https://superjet-eg.com"

    /**
     * UNVERIFIED parameter names (see file header). Kept in one place so
     * pinning them after the first live diff is a three-line change.
     */
    fun searchUrl(fromCityId: String, toCityId: String, date: LocalDate): String =
        "$SEARCH_TRIPS?from_city_id=$fromCityId&to_city_id=$toCityId&date=$date"
}

data class SuperJetCity(val id: String, val name: String, val stations: List<SuperJetStation>)
data class SuperJetStation(val id: String, val name: String)

object SuperJetOwnNormalizers {

    /** /api/cities payload -> cities with their stations. Bad rows drop, never crash. */
    fun parseCities(payload: Any?): List<SuperJetCity> {
        val rows = asList(asMap(payload)?.get("data")) ?: return emptyList()
        val out = ArrayList<SuperJetCity>()
        for (raw in rows) {
            val row = asMap(raw) ?: continue
            val id = jsText(row["id"])
            val name = jsText(row["name"])
            if (id.isEmpty() || name.isEmpty()) continue
            val stations = ArrayList<SuperJetStation>()
            for (sRaw in asList(row["stations"]).orEmpty()) {
                val s = asMap(sRaw) ?: continue
                val sid = jsText(s["id"])
                val sname = jsText(s["name"])
                if (sid.isNotEmpty() && sname.isNotEmpty()) stations += SuperJetStation(sid, sname)
            }
            out += SuperJetCity(id, name, stations)
        }
        return out
    }

    /**
     * City-level picker places (same granularity as the existing
     * Distribusion SuperJet places, so exact-normalised merging in
     * [mergeBusPlaces] groups them under one «القاهرة» entry) plus
     * station places grouped by region for the station picker.
     * Matching is exact normalised name only — «القاهرة - الترجمان»
     * never merges into «القاهرة».
     */
    fun cityPlaces(cities: List<SuperJetCity>): List<BusPlace> = cities.map { city ->
        BusPlace(
            id = "sj-city:${city.id}", name = city.name, region = null,
            operator = BusOperatorIds.SUPERJET, sells = true, sellsFrom = true, sellsTo = true,
        )
    }

    fun stationPlaces(cities: List<SuperJetCity>): List<BusPlace> = cities.flatMap { city ->
        city.stations.map { st ->
            BusPlace(
                id = "sj-station:${st.id}", name = st.name, region = city.name,
                operator = BusOperatorIds.SUPERJET, sells = true, sellsFrom = true, sellsTo = true,
            )
        }
    }

    /** Exact-normalised city lookup for a picker name; null = this API does not serve that name. */
    fun cityForPickerName(cities: List<SuperJetCity>, pickerName: String): SuperJetCity? {
        val key = normaliseBusPlaceName(pickerName)
        if (key.isEmpty()) return null
        return cities.firstOrNull { normaliseBusPlaceName(it.name) == key }
    }

    private fun firstText(row: Map<String, Any?>, vararg keys: String): String {
        for (k in keys) {
            val v = jsText(row[k])
            if (v.isNotEmpty()) return v
        }
        return ""
    }

    /** "2026-12-12 08:30:00" / "2026-12-12T08:30" / "08:30" (+date) -> wall clock, else null. */
    private fun wallClock(raw: String, date: String): String? {
        val v = raw.trim().replace(' ', 'T')
        return when {
            v.length >= 19 && v[10] == 'T' -> v.substring(0, 19)
            v.length == 16 && v[10] == 'T' -> "$v:00"
            Regex("^\\d{2}:\\d{2}(:\\d{2})?$").matches(v) ->
                if (v.length == 5) "${date}T$v:00" else "${date}T$v"
            else -> null
        }
    }

    /**
     * search-trips payload -> SuperJet trips carrying the real count.
     * Only `available_seats` is documented; every other field is read
     * defensively (see header) and a row with no usable departure time
     * is dropped rather than printed at a made-up hour. Only the asked
     * day survives.
     */
    fun parseSearchTrips(payload: Any?, date: String, fromName: String, toName: String): List<BusTrip> {
        if (!isIsoDate(date)) return emptyList()
        val root = asMap(payload)
        val rows = asList(root?.get("data")) ?: asList(payload) ?: return emptyList()
        val trips = ArrayList<BusTrip>()
        for (raw in rows) {
            val row = asMap(raw) ?: continue
            val departRaw = firstText(row, "departure_time", "departure_at", "depart_time", "time", "departure")
            val departAt = wallClock(departRaw, date) ?: continue
            if (!departAt.startsWith(date)) continue
            val arriveAt = wallClock(
                firstText(row, "arrival_time", "arrival_at", "arrive_time", "arrival"), date,
            )?.takeIf { it > departAt }
            val seats = seatsOrNull(row["available_seats"])
            val price = positiveEgp(row["price"] ?: row["fare"] ?: row["ticket_price"])
            val className = firstText(row, "class_name", "category_name", "bus_type", "class", "category")
                .takeIf { it.isNotEmpty() }
            val fromStation = firstText(row, "from_station_name", "departure_station", "from_station")
            val toStation = firstText(row, "to_station_name", "arrival_station", "to_station")
            trips += BusTrip(
                id = "superjet-own:${jsText(row["id"]).ifEmpty { departAt + "|" + (className ?: "") }}",
                operator = BusOperatorIds.SUPERJET,
                departAt = departAt,
                arriveAt = arriveAt,
                durationMin = minutesBetween(departAt, arriveAt),
                className = className,
                fromName = fromStation.ifEmpty { fromName },
                toName = toStation.ifEmpty { toName },
                fareEgp = price,
                seatsLeft = seats,
                seatsTotal = seatsOrNull(row["total_seats"] ?: row["seats_total"]),
                bookable = seats == null || seats > 0,
                bookedOut = when (seats) {
                    null -> null          // no count in the answer: uncertain, never sold out
                    0 -> true             // the operator said zero: really sold out
                    else -> false
                },
            )
            if (trips.size >= BUS_MAX_TRIPS) break
        }
        return trips.sortedBy { it.departAt }
    }

    /**
     * Attach own-API counts onto the existing (Distribusion) SuperJet
     * board. A count moves ONLY onto a trip matched exactly on
     * departure minute AND normalised class name (both sides must name
     * a class; a classless side never matches). Unmatched board trips
     * keep their no-count state; unmatched own-API trips are appended
     * as themselves — they are real SuperJet trips with real counts,
     * and dropping them would hide departures. Nothing is averaged,
     * summed or guessed.
     */
    fun mergeSeats(board: List<BusTrip>, own: List<BusTrip>): List<BusTrip> {
        if (own.isEmpty()) return board
        val used = BooleanArray(own.size)
        val merged = board.map { trip ->
            val idx = own.indices.firstOrNull { i ->
                !used[i] && sameTrip(trip, own[i])
            }
            if (idx == null) {
                trip
            } else {
                used[idx] = true
                val seats = own[idx].seatsLeft
                trip.copy(
                    seatsLeft = seats ?: trip.seatsLeft,
                    seatsTotal = own[idx].seatsTotal ?: trip.seatsTotal,
                    bookedOut = when (seats) {
                        null -> trip.bookedOut
                        0 -> true
                        else -> false
                    },
                    bookable = if (seats == 0) false else trip.bookable,
                )
            }
        }
        val extra = own.filterIndexed { i, _ -> !used[i] }
        return (merged + extra).sortedBy { it.departAt ?: "9999" }
    }

    private fun sameTrip(a: BusTrip, b: BusTrip): Boolean {
        val da = a.departAt ?: return false
        val db = b.departAt ?: return false
        if (da.substring(0, 16) != db.substring(0, 16)) return false
        val ca = a.className?.let { normaliseBusPlaceName(it) }?.takeIf { it.isNotEmpty() } ?: return false
        val cb = b.className?.let { normaliseBusPlaceName(it) }?.takeIf { it.isNotEmpty() } ?: return false
        return ca == cb
    }
}

/** Freshness of a cached seat read — stale is labelled, never dressed as live. */
enum class SeatFreshness { LIVE, STALE, UNAVAILABLE }

data class CachedSeatBoard(
    val trips: List<BusTrip>,
    val fetchedAt: Instant,
    val freshness: SeatFreshness,
) {
    /** Arabic stale label with age in whole minutes; null when live. Western digits per Ahmed's rule. */
    fun staleLabelAr(now: Instant): String? = when (freshness) {
        SeatFreshness.LIVE -> null
        SeatFreshness.UNAVAILABLE -> "المقاعد مش متاحة دلوقتي"
        SeatFreshness.STALE -> {
            val mins = ((now.toEpochMilli() - fetchedAt.toEpochMilli()) / 60_000).coerceAtLeast(1)
            "آخر تحديث من $mins دقيقة"
        }
    }
}

/**
 * Polite single-flight cache in front of the own API (aggregator design:
 * ≥5s between requests to this host, 15-minute live window). The fetch
 * itself is injected so this stays pure/testable; wiring passes the
 * app HTTP layer. A failed/blocked fetch serves the last cache as
 * STALE, or UNAVAILABLE with no trips — never a fabricated count, and
 * after an explicit block the caller must stop (circuit breaker lives
 * in the wiring/dashboard kill switch, per design).
 */
class SuperJetSeatCache(
    private val fetch: suspend (fromCityId: String, toCityId: String, date: LocalDate) -> List<BusTrip>?,
    private val now: () -> Instant = { Instant.now() },
) {
    private data class Entry(val trips: List<BusTrip>, val fetchedAt: Instant)

    private val entries = HashMap<String, Entry>()
    private var lastRequestAt: Instant? = null
    private var inFlight = false

    suspend fun board(fromCityId: String, toCityId: String, date: LocalDate): CachedSeatBoard {
        val key = "$fromCityId>$toCityId@$date"
        val cached = entries[key]
        val t = now()
        if (cached != null && t.toEpochMilli() - cached.fetchedAt.toEpochMilli() <= LIVE_WINDOW_MS) {
            return CachedSeatBoard(cached.trips, cached.fetchedAt, SeatFreshness.LIVE)
        }
        val last = lastRequestAt
        val tooSoon = last != null && t.toEpochMilli() - last.toEpochMilli() < MIN_INTERVAL_MS
        if (inFlight || tooSoon) {
            return cached?.let { CachedSeatBoard(it.trips, it.fetchedAt, SeatFreshness.STALE) }
                ?: CachedSeatBoard(emptyList(), t, SeatFreshness.UNAVAILABLE)
        }
        inFlight = true
        lastRequestAt = t
        val fresh = try {
            fetch(fromCityId, toCityId, date)
        } catch (e: Exception) {
            null
        } finally {
            inFlight = false
        }
        return if (fresh != null) {
            entries[key] = Entry(fresh, t)
            CachedSeatBoard(fresh, t, SeatFreshness.LIVE)
        } else {
            cached?.let { CachedSeatBoard(it.trips, it.fetchedAt, SeatFreshness.STALE) }
                ?: CachedSeatBoard(emptyList(), t, SeatFreshness.UNAVAILABLE)
        }
    }

    companion object {
        const val LIVE_WINDOW_MS = 15 * 60 * 1000L
        const val MIN_INTERVAL_MS = 5_000L
    }
}
