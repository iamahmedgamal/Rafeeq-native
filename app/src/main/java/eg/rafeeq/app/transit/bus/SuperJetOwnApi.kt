package eg.rafeeq.app.transit.bus

import eg.rafeeq.app.i18n.TransitServicesChrome
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.sync.withLock

/**
 * SuperJet's OWN Laravel API (superjet-eg.com/api) — seat counts without
 * any account or token. This is SEPARATE from the Distribusion
 * white-label that powers the website search: Distribusion gives trips +
 * prices with total_seats_left always null for SuperJet; this API gives
 * the seat count. Three SuperJet classes only, NO operator/company
 * field anywhere in the answer — it can only ever speak for SuperJet
 * itself, never "seats per company", and no operator is invented here.
 *
 * VERIFIED CONTRACT (Instinct live read, 2026-12-11):
 * - GET /api/cities, no token: 17 cities / 56 stations, Arabic names
 *   only (Accept-Language: en changes nothing).
 *   {"status":true,"message":"","data":[{"id":19,"name":"القاهرة",
 *   "stations":[{"id":1,"name":"المطار"},{"id":3,"name":"رمسيس"}],
 *   "image":"..."}]}
 * - GET /api/booking/search-trips?station_from_id=&station_to_id=&date=
 *   no token. The parameter names are EXACTLY station_from_id /
 *   station_to_id / date (station ids, not city ids); any other
 *   spelling answers «من محطة مطلوبة». date accepts yyyy-MM-dd (also
 *   dd-MM-yyyy and yyyy/MM/dd — we always send ISO). A past date is an
 *   empty list with status true, not an error.
 * - Search rows: id, degree_id, from_station_id, to_station_id, price,
 *   round_price, back_price, degree ("Five stars"), fromCity, toCity,
 *   fromStation, toStation, bus_type ("Five stars" / "ROYAL" / "VIP"),
 *   timeInMinutes, available_seats, tripTime ("2026-12-12 12:00:00"),
 *   tripDate. Classes: Five stars / Royal Stars / VIP.
 * - available_seats is present on every trip and is the real remaining
 *   inventory (two identical calls 2s apart returned identical counts).
 * - Station pairs are ASYMMETRIC: Alexandria->Cairo returns trips to
 *   Giza (station 6) and zero to Ramses (3) / Torgoman (4). An empty
 *   list therefore does NOT mean the route does not operate — an empty
 *   answer is never cached as "no route" (see [SuperJetSeatCache]).
 * - timeInMinutes is 0 on some trips (incl. Airport trips): duration is
 *   NEVER computed from it; this API publishes no arrival time, so
 *   arriveAt/durationMin stay null rather than invented.
 * - Laravel throttle covers auth routes only; the public GETs return
 *   no rate-limit headers. We still cache politely (aggregator design):
 *   one request per 5s to this host, single-flight, 15-minute cache
 *   labelled live, older cache labelled stale with its age, explicit
 *   block (403/429/captcha shape) = stop and fall back to link-only.
 *
 * Truth rules (unchanged): available_seats == 0 = really sold out;
 * a trip missing from this answer = uncertain, never sold out; no
 * count is ever invented.
 */

object SuperJetOwnEndpoints {
    const val BASE = "https://superjet-eg.com/api"
    const val CITIES = "$BASE/cities"
    const val SEARCH_TRIPS = "$BASE/booking/search-trips"
    // No booking constant here: booking is on the company site (DistribusionEndpoints.SUPERJET_BOOKING_SITE,
    // superjet.com.eg) while seats come from this API host (superjet-eg.com/api). Two domains, on purpose.

    /**
     * Verified parameter names: station_from_id / station_to_id / date.
     * Ids are STATION ids from /api/cities (e.g. Airport = 1), never
     * city ids. Date is always sent ISO yyyy-MM-dd.
     */
    fun searchUrl(fromStationId: String, toStationId: String, date: LocalDate): String =
        "$SEARCH_TRIPS?station_from_id=$fromStationId&station_to_id=$toStationId&date=$date"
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

    /**
     * Exact-normalised STATION lookup — search-trips takes station ids,
     * so this is the lookup the wiring must use. [cityName] (when the
     * picker knows it) disambiguates same-named stations in different
     * cities; without it, an ambiguous name returns null rather than
     * guessing a station (a wrong station silently returns the wrong
     * board, and pairs are asymmetric).
     */
    fun stationForPickerName(
        cities: List<SuperJetCity>,
        pickerName: String,
        cityName: String? = null,
    ): SuperJetStation? {
        val key = normaliseBusPlaceName(pickerName)
        if (key.isEmpty()) return null
        val cityKey = cityName?.let { normaliseBusPlaceName(it) }?.takeIf { it.isNotEmpty() }
        val matches = cities
            .filter { cityKey == null || normaliseBusPlaceName(it.name) == cityKey }
            .flatMap { it.stations }
            .filter { normaliseBusPlaceName(it.name) == key }
        return matches.singleOrNull()
    }

    /**
     * Canonical class name, spelled as the Distribusion board spells it
     * ("5 stars" / "Royal Stars" / "VIP") so [mergeSeats] can match the
     * two boards exactly. Own-API spellings: degree "Five stars",
     * bus_type "ROYAL" for Royal Stars. An unrecognised degree is kept
     * verbatim (the operator's own words); nothing is invented.
     */
    fun canonicalClassName(degree: String, busType: String): String? {
        val d = degree.trim()
        val b = busType.trim()
        return when {
            d.equals("Five stars", ignoreCase = true) ||
                b.equals("Five stars", ignoreCase = true) -> "5 stars"
            d.equals("Royal Stars", ignoreCase = true) ||
                b.equals("ROYAL", ignoreCase = true) ||
                b.equals("Royal Stars", ignoreCase = true) -> "Royal Stars"
            d.equals("VIP", ignoreCase = true) ||
                b.equals("VIP", ignoreCase = true) -> "VIP"
            d.isNotEmpty() -> d
            b.isNotEmpty() -> b
            else -> null
        }
    }

    /** "2026-12-12 12:00:00" (tripTime) -> "2026-12-12T12:00:00", else null. */
    private fun wallClock(raw: String): String? {
        val v = raw.trim().replace(' ', 'T')
        return when {
            v.length >= 19 && v[10] == 'T' -> v.substring(0, 19)
            v.length == 16 && v[10] == 'T' -> "$v:00"
            else -> null
        }
    }

    /**
     * search-trips payload -> SuperJet trips carrying the real count,
     * on the verified field names only. A row with no usable tripTime
     * is dropped rather than printed at a made-up hour; only the asked
     * day survives (tripTime and, when present, tripDate must agree).
     * No arrival/duration: the answer carries none and timeInMinutes
     * is 0 on some trips, so it is never read. seatsTotal stays null —
     * the answer carries no total. status=false / malformed payload =
     * empty list (the caller treats empty as "no trips in this answer",
     * never as "route does not operate" — pairs are asymmetric).
     */
    fun parseSearchTrips(payload: Any?, date: String, fromName: String, toName: String): List<BusTrip> {
        if (!isIsoDate(date)) return emptyList()
        val root = asMap(payload) ?: return emptyList()
        if (root["status"] == false) return emptyList()
        val rows = asList(root["data"]) ?: return emptyList()
        val trips = ArrayList<BusTrip>()
        for (raw in rows) {
            val row = asMap(raw) ?: continue
            val departAt = wallClock(jsText(row["tripTime"])) ?: continue
            if (!departAt.startsWith(date)) continue
            val tripDate = jsText(row["tripDate"])
            if (tripDate.isNotEmpty() && tripDate != date) continue
            val seats = seatsOrNull(row["available_seats"])
            val className = canonicalClassName(jsText(row["degree"]), jsText(row["bus_type"]))
            val fromStation = jsText(row["fromStation"])
            val toStation = jsText(row["toStation"])
            trips += BusTrip(
                id = "superjet-own:${jsText(row["id"]).ifEmpty { departAt + "|" + (className ?: "") }}",
                operator = BusOperatorIds.SUPERJET,
                departAt = departAt,
                arriveAt = null,
                durationMin = null,
                className = className,
                fromName = fromStation.ifEmpty { jsText(row["fromCity"]).ifEmpty { fromName } },
                toName = toStation.ifEmpty { jsText(row["toCity"]).ifEmpty { toName } },
                fareEgp = positiveEgp(row["price"]),
                fareRoundTripEgp = positiveEgp(row["round_price"]),
                seatsLeft = seats,
                seatsTotal = null,
                bookable = seats == null || seats > 0,
                bookedOut = when (seats) {
                    null -> null          // no count in the answer: uncertain, never sold out
                    0 -> true             // the operator said zero: really sold out
                    else -> false
                },
            )
            // The cap is a memory guard, not a filter (review, 22 Dec): breaking at BUS_MAX_TRIPS before the sort
            // kept whichever rows the API happened to send first, so an unordered answer dropped the EARLIEST
            // departures. Parse everything, sort, then take the cap.
        }
        return trips.sortedBy { it.departAt }.take(BUS_MAX_TRIPS)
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
        // take(16), not substring(0, 16) (review, 22 Dec): a board trip from Distribusion carries a shape this
        // file does not control, and a date-only or "HH:mm" departAt would throw StringIndexOutOfBounds here -
        // inside mergeSeats, so a whole board would crash on a trip that is merely short.
        if (da.take(16) != db.take(16)) return false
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
    /**
     * Arabic stale label with its age; null while truly live. A board
     * fetched live and held past the cache's live window reads stale
     * here too — freshness is judged at display time, not fetch time.
     * Western digits per Ahmed's rule.
     */
    fun staleLabelAr(now: Instant): String? {
        // A negative age means the clock moved backwards under us (manual change, NTP correction). The entry then
        // looks "from the future" and the old comparison kept it LIVE for the whole offset - a count presented as
        // current when nothing about it is known (review, 22 Dec). Unknowable age is stale, not live.
        val ageMs = now.toEpochMilli() - fetchedAt.toEpochMilli()
        val effective = if (freshness == SeatFreshness.LIVE &&
            (ageMs < 0 || ageMs > SuperJetSeatCache.LIVE_WINDOW_MS)
        ) SeatFreshness.STALE else freshness
        return when (effective) {
            SeatFreshness.LIVE -> null
            SeatFreshness.UNAVAILABLE -> TransitServicesChrome.tr("المقاعد مش متاحة دلوقتي")
            SeatFreshness.STALE -> {
                val mins = ((now.toEpochMilli() - fetchedAt.toEpochMilli()) / 60_000).coerceAtLeast(1)
                val age = when {
                    mins < 120 -> TransitServicesChrome.tr("آخر تحديث من {n} دقيقة", mapOf("n" to mins))
                    mins < 48 * 60 -> TransitServicesChrome.tr("آخر تحديث من {n} ساعة", mapOf("n" to mins / 60))
                    else -> TransitServicesChrome.tr("آخر تحديث من {n} يوم", mapOf("n" to mins / (24 * 60)))
                }
                age + " · " + TransitServicesChrome.tr("راجع المحطة — المقاعد تتأكد وقت الحجز")
            }
        }
    }
}

/**
 * Polite single-flight cache in front of the own API (aggregator design:
 * ≥5s between requests to this host, 15-minute live window). Keys are
 * STATION ids (search-trips takes station_from_id/station_to_id). The
 * fetch itself is injected so this stays pure/testable; wiring passes
 * the app HTTP layer. Fetch contract: null = failed/blocked, empty
 * list = the API answered with no trips for that pair/date.
 *
 * An empty answer is NEVER stored: station pairs are asymmetric and a
 * past date answers empty, so caching empty would freeze "no route"
 * for 15 minutes on a route that may operate from a sibling station.
 * Empty is served live-but-unstored (the ≥5s interval still bounds
 * repeat asks), or as the previous board labelled STALE when one
 * exists. A failed/blocked fetch serves the last cache as STALE, or
 * UNAVAILABLE with no trips — never a fabricated count, and after an
 * explicit block the caller must stop (circuit breaker lives in the
 * wiring/dashboard kill switch, per design).
 */
class SuperJetSeatCache(
    private val fetch: suspend (fromStationId: String, toStationId: String, date: LocalDate) -> List<BusTrip>?,
    private val now: () -> Instant = { Instant.now() },
) {
    private data class Entry(val trips: List<BusTrip>, val fetchedAt: Instant)

    private val entries = HashMap<String, Entry>()
    // One lock around the whole check-and-fetch (review, 22 Dec): HashMap, the host clock and the single-flight flag
    // were read and written from whichever coroutine called board(), so two searches at once could both fetch and
    // race the map. The mutex is coroutine-aware, so the wait below does not hold a thread.
    private val lock = kotlinx.coroutines.sync.Mutex()
    private var lastHostRequestAt: Instant? = null

    suspend fun board(fromStationId: String, toStationId: String, date: LocalDate): CachedSeatBoard {
        val key = "$fromStationId>$toStationId@$date"
        // Fast path without the lock: a live entry is read-only.
        entries[key]?.let { e ->
            val age = now().toEpochMilli() - e.fetchedAt.toEpochMilli()
            if (age in 0..LIVE_WINDOW_MS) return CachedSeatBoard(e.trips, e.fetchedAt, SeatFreshness.LIVE)
        }
        return lock.withLock {
        val t0 = now()
        val cached = entries[key]
        if (cached != null) {
            val age = t0.toEpochMilli() - cached.fetchedAt.toEpochMilli()
            if (age in 0..LIVE_WINDOW_MS) return@withLock CachedSeatBoard(cached.trips, cached.fetchedAt, SeatFreshness.LIVE)
        }
        // Politeness is a WAIT, not a refusal (review, 22 Dec): the 5s interval used to answer UNAVAILABLE for a
        // different pair asked inside it, which the screen showed as "seats not available" while the API was fine.
        val lastHost = lastHostRequestAt
        if (lastHost != null) {
            val waitMs = MIN_INTERVAL_MS - (now().toEpochMilli() - lastHost.toEpochMilli())
            if (waitMs > 0) kotlinx.coroutines.delay(waitMs)
        }
        val t = now()
        lastHostRequestAt = t
        val fresh = try {
            fetch(fromStationId, toStationId, date)
        } catch (e: kotlinx.coroutines.CancellationException) {
            // Cancellation unwinds (review, 22 Dec): catching it turned a cancelled read into STALE/UNAVAILABLE,
            // which the screen shows as a real answer about seats.
            throw e
        } catch (e: Exception) {
            null
        }
        return when {
            fresh == null ->
                cached?.let { CachedSeatBoard(it.trips, it.fetchedAt, SeatFreshness.STALE) }
                    ?: CachedSeatBoard(emptyList(), t, SeatFreshness.UNAVAILABLE)
            fresh.isEmpty() ->
                // Answered, but no trips for this pair/date. Not stored:
                // empty is not "no route" (asymmetric pairs, past dates).
                cached?.let { CachedSeatBoard(it.trips, it.fetchedAt, SeatFreshness.STALE) }
                    ?: CachedSeatBoard(emptyList(), t, SeatFreshness.LIVE)
            else -> {
                entries[key] = Entry(fresh, t)
                CachedSeatBoard(fresh, t, SeatFreshness.LIVE)
            }
        }
        }
    }

    companion object {
        const val LIVE_WINDOW_MS = 15 * 60 * 1000L
        const val MIN_INTERVAL_MS = 5_000L
    }
}
