package eg.rafeeq.app.transit.bus

import android.util.Log
import eg.rafeeq.app.transit.MiniJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant

/**
 * Direct-from-device bus clients (GoBus + High Jet). NO relay anywhere:
 * the relay existed only because GoBus/HighJet send no CORS header, which
 * is fatal for a WebView and irrelevant for native HTTP — the app calls
 * the operators' own endpoints straight from the phone, with no token
 * and no key (verified live, travel date 2026-12-11).
 *
 * Transport note: the task handoff says "OkHttp"; this repo has NO OkHttp
 * dependency, and the established live seam is [HttpURLConnection] +
 * no new dependency (see trains/EnrApi.kt `UrlConnectionEnrHttp`). The
 * behaviour is identical — a direct GET from the device — so the module
 * follows the repo's seam. If the coordinator adds OkHttp later, swap
 * [UrlConnectionBusHttp] behind the same [BusHttp] interface; nothing
 * else knows these URLs.
 *
 * Every answer carries its read time + source URL in the data layer, for
 * the Sources tab ([BusSources]). Nothing here caches a count: every
 * call is a fresh network read at the moment the user asks.
 */

/** Error kinds, with the same codes the JS relay returns (`readBusTrips` / `readBusSeats` / `readBusPlaces`). */
sealed class BusError(val code: String) {
    /** Bad operator, bad station code, bad date, or a seat map asked without trip ids. Never sent to the network. */
    data object BadRequest : BusError("bad_request")
    /** No response / transport failure. The screen says "غير مؤكد", never a number. */
    data object UpstreamUnreachable : BusError("upstream_unreachable")
    /** The answer arrived but is not the shape the normalizer reads. */
    data object UpstreamUnreadable : BusError("upstream_unreadable")
    /** HTTP 401/403: the operator gated its public endpoint. The board falls back to the handoff card, never to a number. */
    data object Gated : BusError("upstream_gated")
}

sealed interface BusTripsResult {
    val operator: String
    val readAt: Instant
    val sourceUrl: String
    val bookUrl: String
    data class Ok(
        override val operator: String,
        val trips: List<BusTrip>,
        override val readAt: Instant,
        override val sourceUrl: String,
        override val bookUrl: String,
    ) : BusTripsResult
    data class Failed(
        override val operator: String,
        val error: BusError,
        override val readAt: Instant,
        override val sourceUrl: String,
        override val bookUrl: String,
    ) : BusTripsResult
}

sealed interface BusPlacesResult {
    val operator: String
    val readAt: Instant
    val sourceUrl: String
    data class Ok(
        override val operator: String,
        val places: List<BusPlace>,
        /** High Jet routes in published stop order; always empty for GoBus. */
        val routes: List<BusRoute>,
        override val readAt: Instant,
        override val sourceUrl: String,
    ) : BusPlacesResult
    data class Failed(
        override val operator: String,
        val error: BusError,
        override val readAt: Instant,
        override val sourceUrl: String,
    ) : BusPlacesResult
}

sealed interface BusSeatMapResult {
    val operator: String
    val readAt: Instant
    val sourceUrl: String
    data class Ok(
        override val operator: String,
        val map: BusSeatMap,
        override val readAt: Instant,
        override val sourceUrl: String,
    ) : BusSeatMapResult
    data class Failed(
        override val operator: String,
        val error: BusError,
        override val readAt: Instant,
        override val sourceUrl: String,
    ) : BusSeatMapResult
}

/** Endpoint table — port of BUS_OPERATORS in server/_liveBus.js. Fixed hosts only; no caller-supplied URL is ever fetched. */
object BusEndpoints {
    const val GOBUS_SITE = "https://go-bus.com"
    const val GOBUS_NETWORK = "https://go-bus.com/api/regionsWithStations"
    const val HIGHJET_SITE = "https://www.new.highjet-eg.com"
    const val HIGHJET_ROUTES = "https://www.new.highjet-eg.com/api/routes.php"
    const val HIGHJET_STOPS = "https://www.new.highjet-eg.com/api/stops.php"

    /** GoBus trips. Returns "" unless the codes (1–6 digits) and the date are valid — an empty `to` answers 500 HTML. */
    fun gobusTripsUrl(from: String, to: String, dateIso: String): String {
        val f = stationCodeOf(from)
        val t = stationCodeOf(to)
        val dmy = dmyOf(dateIso)
        if (f.isEmpty() || t.isEmpty() || dmy.isEmpty()) return ""
        return "https://go-bus.com/api/getTrips?from=$f&to=$t&tripDate=$dmy"
    }

    /** GoBus seat map. Returns "" unless both trip ids are 1–12 digits. */
    fun gobusSeatsUrl(tripDataId: String, tripSubDataId: String): String {
        val a = tripIdOf(tripDataId)
        val b = tripIdOf(tripSubDataId)
        if (a.isEmpty() || b.isEmpty()) return ""
        return "https://go-bus.com/api/getSeats?TripData_Id=$a&TripSubData_Id=$b"
    }

    /**
     * GoBus's own search page, opened on the trip's route.
     *
     * The parameter names are GoBus's, read from the page that consumes them: the search screen reads `from`, `to`,
     * `firstDate`, `returnDate` and `typeTrip` from the query (verified in its own bundle, 22 Dec). The old URL used
     * `departureStation`/`arrivalStation`, which nothing on the page reads — the whole query was ignored and the
     * traveller landed on a generic search.
     *
     * The date is deliberately NOT sent, and this was measured rather than assumed: a link carrying
     * `firstDate=2026-12-25T00:00:00.000Z` was opened cold in a browser (22 Dec, no clicking). The page replaced the
     * parameter with its own timestamp (`firstDate=2026-12-22T13:00:39.128Z`) and listed Tuesday 22/12 trips - the
     * day of the visit, not the day in the link. So a dated link would promise a day it cannot keep; the sheet prints
     * the travel day instead and the traveller picks it on the site.
     */
    fun gobusBookUrl(from: String, to: String): String {
        val f = stationCodeOf(from)
        val t = stationCodeOf(to)
        if (f.isEmpty() || t.isEmpty()) return GOBUS_SITE
        return "https://go-bus.com/search?from=$f&to=$t&typeTrip=1"
    }

    /** High Jet trips. `from`/`to` are stop ids; empty means "any" and the parameter is omitted (as in the JS). */
    fun highJetTripsUrl(dateIso: String, from: String? = null, to: String? = null): String {
        if (!isIsoDate(dateIso)) return ""
        val f = from?.let { stationCodeOf(it) }.orEmpty()
        val t = to?.let { stationCodeOf(it) }.orEmpty()
        var url = "https://www.new.highjet-eg.com/api/trips.php?date=$dateIso"
        if (f.isNotEmpty()) url += "&boarding_stop_id=$f"
        if (t.isNotEmpty()) url += "&alighting_stop_id=$t"
        return url
    }

    fun highJetBookUrl(from: String, to: String, dateIso: String): String {
        val f = stationCodeOf(from)
        val t = stationCodeOf(to)
        if (f.isEmpty() || t.isEmpty() || !isIsoDate(dateIso)) return HIGHJET_SITE
        return "https://www.new.highjet-eg.com/trips.html?from_stop_id=$f&to_stop_id=$t&date=$dateIso"
    }
}

/** One HTTP answer. `body` is set only for 2xx; any other status arrives with an empty body but its real status, so a 401/403 gate ([BusError.Gated]) is never confused with a dead network. */
data class BusHttpResponse(val status: Int, val body: String)

/** Minimal HTTP seam so the client is testable without a network and swappable later (mirrors trains EnrHttp). */
interface BusHttp {
    /** Returns the response, or null on any transport failure (no answer at all). */
    suspend fun get(url: String): BusHttpResponse?
}

class UrlConnectionBusHttp(
    private val connectTimeoutMs: Int = 10_000,
    private val readTimeoutMs: Int = 15_000, // JS READ_TIMEOUT_MS in _liveBus.js; Distribusion handover timeout is the same 15 s
) : BusHttp {
    override suspend fun get(url: String): BusHttpResponse? = withContext(Dispatchers.IO) {
        withTimeoutOrNull(readTimeoutMs.toLong() + connectTimeoutMs) {
            runCatching {
                val conn = URL(url).openConnection() as HttpURLConnection
                // Always release the socket, including the non-2xx path the retry loop walks (Gemini, 23 Dec).
                try {
                    conn.requestMethod = "GET"
                    conn.setRequestProperty("Accept", "application/json")
                    conn.setRequestProperty("User-Agent", "Rafeeq/1.0 (+https://rafeeq-eg.pages.dev)")
                    conn.useCaches = false
                    conn.connectTimeout = connectTimeoutMs
                    conn.readTimeout = readTimeoutMs
                    conn.connect()
                    val status = conn.responseCode
                    if (status !in 200..299) return@runCatching BusHttpResponse(status, "")
                    val body = BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
                    BusHttpResponse(status, body)
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
        }
    }
}

/**
 * A GET that is asked again when it came back with no answer at all (a transport failure or a timeout) or with
 * a 5xx: twice, one second then three seconds apart. A 401/403 is a gate, not a bad network, so it is never
 * retried.
 *
 * Why: on the emulator run of 2026-12-16 GoBus's 22 KB `regionsWithStations` answer dropped once and the
 * picker spent the whole visit without GoBus's station list («قائمة محطات جو باص ما اتحمّلتش دلوقتي»), so a
 * city pick could only ask the other companies. A user on a weak mobile network in Egypt meets the same drop;
 * one retry is the difference between a complete list and a silently partial one.
 */
class RetryingBusHttp(
    private val inner: BusHttp,
    private val delaysMs: List<Long> = listOf(1_000L, 3_000L),
) : BusHttp {
    override suspend fun get(url: String): BusHttpResponse? {
        var answer = inner.get(url)
        var attempt = 0
        while (attempt < delaysMs.size && (answer == null || (answer.status !in 200..299 && answer.status != 401 && answer.status != 403 && answer.status != 429))) {
            delay(delaysMs[attempt])
            attempt++
            answer = inner.get(url)
        }
        return answer
    }
}

/**
 * The answer the screen needs: either trips with a provenance line, or a
 * failure that carries the operator's own booking page so the person can
 * still act. Port of `readBusTrips` / `readBusSeats` / `readBusPlaces`
 * in server/_liveBus.js — minus the relay, which native does not need.
 */
class BusApi(
    private val http: BusHttp = UrlConnectionBusHttp(),
    /** Station lists retry once the network drops: the whole picker depends on them. */
    private val placesHttp: BusHttp = RetryingBusHttp(http),
    /**
     * The clock the SuperJet rate limit reads. A seam only: the default is the Android uptime clock, and a JVM
     * unit test passes a fixed one, because `android.os.SystemClock` is a throwing stub outside a device.
     */
    private val clock: () -> Long = { android.os.SystemClock.elapsedRealtime() },
) {

    private val superJetLock = Mutex()
    private var lastSuperJetRequest: Long? = null
    private var superJetBlocked = false

    suspend fun readSuperJetPlaces(): BusPlacesResult {
        val op = BusOperatorIds.SUPERJET
        val url = SuperJetOwnEndpoints.CITIES
        val at = Instant.now()
        val response = placesHttp.get(url) ?: return BusPlacesResult.Failed(op, BusError.UpstreamUnreachable, at, url)
        if (response.status in listOf(401, 403, 429)) return BusPlacesResult.Failed(op, BusError.Gated, at, url)
        if (response.status !in 200..299) return BusPlacesResult.Failed(op, BusError.UpstreamUnreachable, at, url)
        val cities = runCatching { SuperJetOwnNormalizers.parseCities(MiniJson.parse(response.body)) }.getOrNull().orEmpty()
        val places = SuperJetOwnNormalizers.cityPlaces(cities) + SuperJetOwnNormalizers.stationPlaces(cities)
        if (places.none { it.id.startsWith("sj-station:") }) return BusPlacesResult.Failed(op, BusError.UpstreamUnreadable, at, url)
        return BusPlacesResult.Ok(op, places, emptyList(), at, url)
    }

    suspend fun readSuperJetTrips(from: BusPlace, to: BusPlace, date: java.time.LocalDate): BusTripsResult {
        val op = BusOperatorIds.SUPERJET
        val book = DistribusionEndpoints.SUPERJET_BOOKING_SITE
        val f = from.id.takeIf { it.startsWith("sj-station:") }?.removePrefix("sj-station:")?.let { stationCodeOf(it) }.orEmpty()
        val t = to.id.takeIf { it.startsWith("sj-station:") }?.removePrefix("sj-station:")?.let { stationCodeOf(it) }.orEmpty()
        if (f.isEmpty() || t.isEmpty() || f == t) {
            return BusTripsResult.Failed(op, BusError.BadRequest, Instant.now(), "", book)
        }
        val url = SuperJetOwnEndpoints.searchUrl(f, t, date)
        return superJetLock.withLock {
            if (superJetBlocked) return@withLock BusTripsResult.Failed(op, BusError.Gated, Instant.now(), url, book)
            lastSuperJetRequest?.let { val wait = 5_000L - (clock() - it); if (wait > 0) delay(wait) }
            lastSuperJetRequest = clock()
            val at = Instant.now()
            val response = http.get(url) ?: return@withLock BusTripsResult.Failed(op, BusError.UpstreamUnreachable, at, url, book)
            if (response.status in listOf(401, 403, 429)) {
                superJetBlocked = true // do not automatically retry after an explicit block
                return@withLock BusTripsResult.Failed(op, BusError.Gated, at, url, book)
            }
            if (response.status !in 200..299) return@withLock BusTripsResult.Failed(op, BusError.UpstreamUnreachable, at, url, book)
            val root = runCatching { asMap(MiniJson.parse(response.body)) }.getOrNull()
            if (root == null || root["status"] != true || asList(root["data"]) == null) {
                return@withLock BusTripsResult.Failed(op, BusError.UpstreamUnreadable, at, url, book)
            }
            // Counts belong to a station pair, not merely the coach id.
            val trips = SuperJetOwnNormalizers.parseSearchTrips(root, date.toString(), from.name, to.name)
                .map { it.copy(id = "${it.id}:$f:$t") }
            if (asList(root["data"]).orEmpty().isNotEmpty() && trips.isEmpty()) {
                return@withLock BusTripsResult.Failed(op, BusError.UpstreamUnreadable, at, url, book)
            }
            BusTripsResult.Ok(op, trips, at, url, book)
        }
    }

    /** Blue Bus, through the same HTTP seam (see DistribusionApi.kt). */
    val distribusion: DistribusionApi = DistribusionApi(RetryingBusHttp(http))

    suspend fun readBusTrips(operator: String, from: String, to: String, dateIso: String): BusTripsResult {
        val readAt = Instant.now()
        val url = when (operator) {
            BusOperatorIds.GOBUS -> BusEndpoints.gobusTripsUrl(from, to, dateIso)
            BusOperatorIds.HIGHJET -> BusEndpoints.highJetTripsUrl(dateIso, from, to)
            else -> ""
        }
        val bookUrl = when (operator) {
            BusOperatorIds.GOBUS -> BusEndpoints.gobusBookUrl(from, to)
            BusOperatorIds.HIGHJET -> BusEndpoints.highJetBookUrl(from, to, dateIso)
            else -> ""
        }
        if (url.isEmpty() || bookUrl.isEmpty() || !isIsoDate(dateIso)) {
            return BusTripsResult.Failed(operator, BusError.BadRequest, readAt, url, bookUrl)
        }
        val resp = http.get(url) ?: return BusTripsResult.Failed(operator, BusError.UpstreamUnreachable, readAt, url, bookUrl)
        if (resp.status == 401 || resp.status == 403) {
            return BusTripsResult.Failed(operator, BusError.Gated, readAt, url, bookUrl)
        }
        if (resp.status !in 200..299) {
            return BusTripsResult.Failed(operator, BusError.UpstreamUnreachable, readAt, url, bookUrl)
        }
        val trips = runCatching {
            val payload = MiniJson.parse(resp.body)
            if (operator == BusOperatorIds.GOBUS) BusNormalizers.normalizeGoBusTrips(payload, dateIso)
            else BusNormalizers.normalizeHighJetTrips(payload, dateIso)
        }.getOrNull() ?: return BusTripsResult.Failed(operator, BusError.UpstreamUnreadable, readAt, url, bookUrl)
        return BusTripsResult.Ok(operator, trips, readAt, url, bookUrl)
    }

    /** One trip's seat map, read on request. Nothing is cached: a seat that was free can be gone minutes later. */
    suspend fun readBusSeats(trip: BusTrip): BusSeatMapResult {
        val readAt = Instant.now()
        val operator = BusOperatorIds.GOBUS
        val url = BusEndpoints.gobusSeatsUrl(
            trip.tripDataId?.toString() ?: "",
            trip.tripSubDataId?.toString() ?: "",
        )
        if (trip.operator != BusOperatorIds.GOBUS || url.isEmpty()) {
            return BusSeatMapResult.Failed(operator, BusError.BadRequest, readAt, url)
        }
        val resp = http.get(url) ?: return BusSeatMapResult.Failed(operator, BusError.UpstreamUnreachable, readAt, url)
        if (resp.status == 401 || resp.status == 403) {
            return BusSeatMapResult.Failed(operator, BusError.Gated, readAt, url)
        }
        if (resp.status !in 200..299) {
            return BusSeatMapResult.Failed(operator, BusError.UpstreamUnreachable, readAt, url)
        }
        val counts = runCatching { BusNormalizers.normalizeGoBusSeats(MiniJson.parse(resp.body)) }.getOrNull()
            ?: return BusSeatMapResult.Failed(operator, BusError.UpstreamUnreadable, readAt, url)
        return BusSeatMapResult.Ok(
            operator = operator,
            map = BusSeatMap(
                seats = counts.seats, total = counts.total, free = counts.free,
                taken = counts.taken, offline = counts.offline, unknown = counts.unknown,
                readAtMillis = readAt.toEpochMilli(), sourceUrl = url,
            ),
            readAt = readAt, sourceUrl = url,
        )
    }

    suspend fun readBusPlaces(operator: String): BusPlacesResult {
        val readAt = Instant.now()
        val result = readBusPlacesOnce(operator, readAt)
        if (result is BusPlacesResult.Failed) {
            // One line per failure so a repeating source failure is visible instead of looking like a network
            // day: operator, error, the URL that failed and when.
            Log.w(TAG_BUS, "places ${operator} failed (${result.error}) url=${result.sourceUrl} at=${readAt}")
        }
        return result
    }

    private suspend fun readBusPlacesOnce(operator: String, readAt: Instant): BusPlacesResult {
        return when (operator) {
            BusOperatorIds.GOBUS -> {
                val url = BusEndpoints.GOBUS_NETWORK
                val resp = placesHttp.get(url) ?: return BusPlacesResult.Failed(operator, BusError.UpstreamUnreachable, readAt, url)
                if (resp.status == 401 || resp.status == 403) {
                    return BusPlacesResult.Failed(operator, BusError.Gated, readAt, url)
                }
                if (resp.status !in 200..299) {
                    return BusPlacesResult.Failed(operator, BusError.UpstreamUnreachable, readAt, url)
                }
                val places = runCatching { BusNormalizers.normalizeGoBusPlaces(MiniJson.parse(resp.body)) }.getOrNull()
                    ?: return BusPlacesResult.Failed(operator, BusError.UpstreamUnreadable, readAt, url)
                BusPlacesResult.Ok(operator, places, emptyList(), readAt, url)
            }
            BusOperatorIds.HIGHJET -> {
                val url = BusEndpoints.HIGHJET_ROUTES
                val routesResp = placesHttp.get(url) ?: return BusPlacesResult.Failed(operator, BusError.UpstreamUnreachable, readAt, url)
                val stopsResp = placesHttp.get(BusEndpoints.HIGHJET_STOPS)
                    ?: return BusPlacesResult.Failed(operator, BusError.UpstreamUnreachable, readAt, url)
                if (routesResp.status == 401 || routesResp.status == 403 || stopsResp.status == 401 || stopsResp.status == 403) {
                    return BusPlacesResult.Failed(operator, BusError.Gated, readAt, url)
                }
                if (routesResp.status !in 200..299 || stopsResp.status !in 200..299) {
                    return BusPlacesResult.Failed(operator, BusError.UpstreamUnreachable, readAt, url)
                }
                val (places, routes) = runCatching {
                    BusNormalizers.normalizeHighJetNetwork(MiniJson.parse(routesResp.body), MiniJson.parse(stopsResp.body))
                }.getOrNull() ?: return BusPlacesResult.Failed(operator, BusError.UpstreamUnreadable, readAt, url)
                BusPlacesResult.Ok(operator, places, routes, readAt, url)
            }
            else -> BusPlacesResult.Failed(operator, BusError.BadRequest, readAt, "")
        }
    }

    companion object {
        const val TAG_BUS = "RafeeqBus"
    }
}
