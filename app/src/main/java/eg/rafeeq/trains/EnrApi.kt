package eg.rafeeq.trains

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.Instant
import java.time.LocalDate
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * ENR (Egyptian National Railways) booking-engine client.
 *
 * Endpoints — all public, no session, no API key (verified in the React tree
 * 2026-12-08, and re-verified live 2026-12-09 17:38 UTC: the timetable endpoint
 * answered with real trips for 2026-12-08…09):
 * - GET https://obs.enr.gov.eg/api/v1/tickets/search — day board + seat counts.
 *   Slow: 6–15 s observed. Timeout 45 s (a shorter timeout turns a slow correct
 *   answer into "unknown").
 * - GET https://obs.enr.gov.eg/api/v1/trainWorkOrders/timeTable?from=&to= — the
 *   whole day's timetable (~220 KB gzipped/day). `to` is inclusive; the window
 *   starts the day before because a train boarded after midnight belongs to the
 *   previous day's answer.
 * - GET https://obs.enr.gov.eg/api/v1/serviceTripPoints/obsStations — station names.
 * - Booking page (for the user, not the API): the Arabic page, one source —
 *   see [TrainsDesignLogic.RAILWAY_BOOKING].
 *
 * WARNING — undocumented API: ENR publishes no docs, no versioning promise and no
 * SLA for these endpoints. They work today; they can change shape or disappear
 * without notice. That is why every parse is strict (a train that does not
 * reconcile is dropped and counted, never guessed at) and why the repository
 * always keeps the last good board in Room + the official booking ACTION on
 * screen (a "book officially" button is how the user buys a ticket, not a source
 * citation; its full attribution entry lives in the Sources tab — TrainsSources.kt).
 * Availability truth (Instinct, 2026-12-09, applied as-is): NO live GPS and NO
 * GTFS-Realtime on ENR's side either. Seat availability is read DIRECTLY from
 * the booking API above, with no token, counted per class separately and per
 * exact sector asked about (from→to). A count of 0 for a class/sector means
 * really sold out; a train MISSING from the answer means "uncertain", NEVER
 * sold out ([SeatAvailability.NotFound] is the Uncertain state — see
 * TrainsModels.kt). There is no map and no vehicle location on a map.
 * If ENR ever publishes a documented API, swap [EnrHttp] only — the
 * repository and UI do not know these URLs.
 *
 * Zero new dependencies: [HttpURLConnection] + `org.json` (bundled on Android).
 * If Rafeeq-native already uses OkHttp/Retrofit, the coordinator may replace
 * [UrlConnectionEnrHttp] with an OkHttp one behind the same [EnrHttp] seam.
 */

val CAIRO_ZONE: ZoneId = ZoneId.of("Africa/Cairo")
private val ISO_DATE: DateTimeFormatter = DateTimeFormatter.ISO_LOCAL_DATE

object EnrEndpoints {
    const val SEARCH = "https://obs.enr.gov.eg/api/v1/tickets/search"
    const val TIMETABLE = "https://obs.enr.gov.eg/api/v1/trainWorkOrders/timeTable"
    const val STATIONS = "https://obs.enr.gov.eg/api/v1/serviceTripPoints/obsStations"
    /**
     * صفحة الحجز الرسمية — **مصدر واحد** (مراجعة ٢١ ديسمبر): كانت `/en/` هنا و`/ar/` في شاشة القطارات،
     * فنفس الرحلة بتفتح صفحتين مختلفتين. الصفحة العربية هي اللي المستخدم بيشوفها في التطبيق.
     */
    const val BOOKING_PAGE: String = eg.rafeeq.trains.TrainsDesignLogic.RAILWAY_BOOKING

    /** The official booking page for one route + date. `trainNumber` must NOT be added — it breaks the page. */
    fun bookingLink(from: EnrStation, to: EnrStation, date: LocalDate): String {
        if (from.id == to.id) return BOOKING_PAGE
        val back = date.plusDays(1).format(ISO_DATE)
        val q = "from=${enc(from.en)}&to=${enc(to.en)}&trip=oneway" +
            "&departure=${date.format(ISO_DATE)}&back=$back"
        return "$BOOKING_PAGE?$q"
    }

    private fun enc(v: String) = URLEncoder.encode(v, Charsets.UTF_8.name())
}

/**
 * Intercity-bus relay config (Instinct, 2026-12-09: bus availability comes
 * from the bus company's own site, via their relay).
 *
 * BLOCKED: no relay endpoint has been provided anywhere — no relay config
 * exists in this file, in TrainsSources.kt, or anywhere else in the trains
 * module (searched 2026-12-09). [ENDPOINT_URL] stays null until Instinct /
 * Ahmed supplies the relay URL AND its response shape. Do NOT invent a URL
 * here: a guessed relay would silently answer for the wrong company/site.
 */
object IntercityBusRelay {
    val ENDPOINT_URL: String? = null
}

/** Minimal HTTP seam so the client is testable without a network and swappable later. */
interface EnrHttp {
    /** Returns the response body, or null on any transport/HTTP failure. */
    suspend fun get(url: String): String?
}

class UrlConnectionEnrHttp(
    private val connectTimeoutMs: Int = 10_000,
    private val readTimeoutMs: Int = 45_000,
) : EnrHttp {
    override suspend fun get(url: String): String? = withContext(Dispatchers.IO) {
        withTimeoutOrNull(readTimeoutMs.toLong() + connectTimeoutMs) {
            runCatching {
                val conn = URL(url).openConnection() as HttpURLConnection
                // Always release the socket: the early return on a non-2xx left it open, and every retry opened
                // another one (Gemini review, 23 Dec).
                try {
                    conn.requestMethod = "GET"
                    conn.setRequestProperty("Accept", "application/json")
                    conn.connectTimeout = connectTimeoutMs
                    conn.readTimeout = readTimeoutMs
                    conn.connect()
                    if (conn.responseCode !in 200..299) return@runCatching null
                    BufferedReader(InputStreamReader(conn.inputStream, Charsets.UTF_8)).use { it.readText() }
                } finally {
                    conn.disconnect()
                }
            }.getOrNull()
        }
    }
}

// ── JSON helpers: strict, Arabic-Indic-digit aware ────────────────────────────

/** ENR prints Arabic-Indic digits in some fields; read them before matching. */
internal fun enrDigits(value: Any?): Any? {
    val s = value as? String ?: return value
    val t = s.trim().replace(Regex("[٠-٩۰-۹]")) { m ->
        val c = m.value[0]
        (c.code - if (c < '۰') 0x660 else 0x6f0).toString()
    }
    return if (t.matches(Regex("\\d+"))) t.toLongOrNull() ?: value else value
}

internal fun nonNegativeInt(value: Any?): Int? {
    val v = enrDigits(value)
    return when (v) {
        is Int -> v.takeIf { it >= 0 }
        is Long -> if (v in 0..Int.MAX_VALUE) v.toInt() else null
        is Number -> v.toDouble().takeIf { it.isFinite() && it >= 0 && it <= Int.MAX_VALUE && it % 1.0 == 0.0 }?.toInt()
        else -> null
    }
}

private fun JSONObject.optLenient(key: String): Any? =
    if (has(key) && !isNull(key)) get(key) else null

/** Cairo wall-clock stamp "yyyy-MM-dd'T'HH:mm" — the only shape two readings are compared in. */
fun cairoStamp(iso: String): String = runCatching {
    OffsetDateTime.parse(iso).atZoneSameInstant(CAIRO_ZONE)
        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm"))
}.getOrDefault("")

// ── Station-id matching (the flat ids are rounded doubles — trust with care) ──

private fun roundedId(value: Any?): Double? {
    val s = value?.toString() ?: return null
    return if (s.matches(Regex("\\d+"))) s.toDoubleOrNull() else null
}

private fun stationDoubleIsUnique(id: String): Boolean {
    val rounded = roundedId(id) ?: return false
    return EnrStations.ALL.count { roundedId(it.id) == rounded } == 1
}

/** Prefer the exact nested id or station name; flat ids prove a route only when unique. */
private fun answerStationMatches(stationObj: JSONObject?, flatId: Any?, expected: EnrStation): Boolean {
    val nestedId = stationObj?.optLenient("id")?.toString()
    if (nestedId != null) return nestedId == expected.id
    val name = (stationObj?.optLenient("name") as? String)?.trim()?.uppercase()
    if (name != null) return name == expected.en.trim().uppercase()
    val flat = roundedId(flatId) ?: return false
    return flat == roundedId(expected.id) && stationDoubleIsUnique(expected.id)
}

// ── Day board: GET /api/v1/tickets/search ────────────────────────────────────

sealed interface DayResult {
    data class Ok(val trains: List<Train>, val skipped: Int, val readAt: Instant) : DayResult
    data class Empty(val readAt: Instant) : DayResult          // railway answered: nothing on sale
    data class Unlinked(val readAt: Instant) : DayResult       // station the engine does not know
    data class Invalid(val readAt: Instant) : DayResult        // same station, or bad date
    data class Error(val readAt: Instant, val reason: String) : DayResult
}

class EnrApi(private val http: EnrHttp = UrlConnectionEnrHttp()) {

    suspend fun fetchDayBoard(from: EnrStation, to: EnrStation, date: LocalDate): DayResult {
        val readAt = Instant.now()
        if (from.id == to.id) return DayResult.Invalid(readAt)
        val url = EnrEndpoints.SEARCH + "?" + listOf(
            "from" to from.id, "to" to to.id,
            "departureDate" to date.format(ISO_DATE),
            "transfers" to "false", "with_reservations" to "true",
            "without_reservations" to "false", "skip_places_information" to "true",
            "project" to "enr",
        ).joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, Charsets.UTF_8.name())}" }
        val body = http.get(url) ?: return DayResult.Error(readAt, "no response")
        return parseDayBoard(body, from, to, date, readAt)
    }

    /** One train, one segment, one date — the per-card "check seats now" call. */
    suspend fun fetchSeats(
        from: EnrStation, to: EnrStation, trainNumber: String, date: LocalDate,
    ): SeatAvailability {
        val readAt = Instant.now()
        val source = SourceAttribution(
            labelAr = "الحجز الرسمي — السكة الحديد",
            url = EnrEndpoints.bookingLink(from, to, date),
            readAt = readAt,
        )
        if (from.id == to.id || !trainNumber.matches(Regex("\\d{1,5}"))) {
            return SeatAvailability.Unknown(readAt, "invalid search")
        }
        val url = EnrEndpoints.SEARCH + "?" + listOf(
            "from" to from.id, "to" to to.id, "trainNumber" to trainNumber,
            "departureDate" to date.format(ISO_DATE),
            "transfers" to "false", "with_reservations" to "true",
            "without_reservations" to "false", "skip_places_information" to "true",
            "project" to "enr",
        ).joinToString("&") { (k, v) -> "$k=${URLEncoder.encode(v, Charsets.UTF_8.name())}" }
        val body = http.get(url) ?: return SeatAvailability.Unknown(readAt, "no response")
        return parseSeats(body, trainNumber, from, to, date, readAt, source)
    }

    suspend fun fetchTimetable(date: LocalDate): TimetableResult {
        val readAt = Instant.now()
        // Window starts the day before: a train boarded after midnight belongs to the previous day.
        val from = date.minusDays(1).format(ISO_DATE)
        val url = "${EnrEndpoints.TIMETABLE}?from=$from&to=${date.format(ISO_DATE)}"
        val body = http.get(url) ?: return TimetableResult.Error(readAt, "no response")
        val trips = parseTimetable(body)
        if (trips.isEmpty()) return TimetableResult.Error(readAt, "unreadable answer")
        return TimetableResult.Ok(trips, readAt)
    }

    /** Station id → (ar, en) names, for stop lists (timetable carries ids only). Cached per session by the repo. */
    suspend fun fetchStationNames(): Map<String, Pair<String, String>> {
        val body = http.get(EnrEndpoints.STATIONS) ?: return emptyMap()
        return runCatching {
            val arr = JSONArray(body)
            val out = mutableMapOf<String, Pair<String, String>>()
            for (i in 0 until arr.length()) {
                val row = arr.optJSONObject(i) ?: continue
                val id = row.optLenient("id")?.toString() ?: continue
                val ar = (row.optJSONObject("localizationMap")?.optString("ar") ?: "").trim()
                val en = (row.optString("name") ?: "").trim()
                if (ar.isNotEmpty() || en.isNotEmpty()) out[id] = ar to en
            }
            out
        }.getOrDefault(emptyMap())
    }

    /**
     * Intercity-bus availability: from the bus company's own site, via their
     * relay (see [IntercityBusRelay]). Until the relay endpoint + its response
     * shape are supplied, this always returns [BusAvailability.Uncertain] and
     * the UI must show "غير مؤكد" — never an available / sold-out claim.
     */
    suspend fun fetchBusAvailability(
        operator: String, from: String, to: String, date: LocalDate, tripId: String?,
    ): BusAvailability {
        IntercityBusRelay.ENDPOINT_URL
            ?: return BusAvailability.Uncertain("relay endpoint not provided yet")
        // Endpoint known but the relay's request/response shape is not: do not
        // guess a call shape. Treat as uncertain until the contract is shared.
        return BusAvailability.Uncertain("relay response shape not wired yet")
    }

    // ── Pure parsing (unit-testable without a network) ────────────────────────

    fun parseDayBoard(
        body: String, from: EnrStation, to: EnrStation, date: LocalDate, readAt: Instant,
    ): DayResult = runCatching {
        val routes = JSONArray(body)
        if (routes.length() == 0) return DayResult.Empty(readAt)
        val trains = mutableListOf<Train>()
        var skipped = 0
        for (i in 0 until routes.length()) {
            val train = runCatching { readTrain(routes.optJSONObject(i), from, to, date, readAt) }.getOrNull()
            if (train != null) trains += train else skipped++
        }
        trains.sortWith(compareBy({ it.departIso }, { it.number }))
        if (trains.isEmpty()) return DayResult.Error(readAt, "unreadable answer")
        DayResult.Ok(trains, skipped, readAt)
    }.getOrElse { DayResult.Error(readAt, "bad json") }

    /**
     * One route out of the day answer, or null when it cannot be printed as it stands.
     * Rules (from the React tree, verified on 162 trains over six route-days):
     * one step, the two stations asked about, the date asked about, a 1–5 digit
     * train number, coaches whose seat counts add up to the total ENR itself prints.
     */
    fun readTrain(
        route: JSONObject?, from: EnrStation, to: EnrStation, date: LocalDate, readAt: Instant,
    ): Train? {
        if (route == null) return null
        val steps = route.optJSONArray("steps") ?: return null
        if (steps.length() != 1) return null
        val step = steps.optJSONObject(0) ?: return null
        if (!answerStationMatches(step.optJSONObject("from"), step.optLenient("fromId"), from)) return null
        if (!answerStationMatches(step.optJSONObject("to"), step.optLenient("toId"), to)) return null
        val day = (step.optString("fromDate") ?: "").take(10)
        if (day != date.format(ISO_DATE)) return null
        val no = (step.optJSONObject("train")?.optString("name") ?: "").trim()
        if (!no.matches(Regex("\\d{1,5}"))) return null
        val coaches = step.optJSONObject("train")?.optJSONArray("servicePoints")

        val byClass = linkedMapOf<String, TrainClassAvailability>()
        // ENR's own sold-out flag for this journey. Observed false on every step we have ever read; carried so a
        // true can be honoured, never inferred.
        val soldOut = step.optBoolean("noSeats", false)
        var sum = 0
        var completeClasses = coaches != null && coaches.length() > 0
        for (i in 0 until (coaches?.length() ?: 0)) {
            val coach = coaches?.optJSONObject(i)
            val name = coach?.optJSONObject("coachClass")?.optString("shortName")?.takeIf { it.isNotBlank() }
            val seats = nonNegativeInt(coach?.optJSONObject("params")?.optLenient("seatCount"))
            if (coach == null || name == null || seats == null || sum > Int.MAX_VALUE - seats) {
                completeClasses = false
                break
            }
            sum += seats
            val sourceClass = coach.optJSONObject("coachClass")?.optJSONObject("localizationMap")
                ?.optString("ar")?.trim()?.takeIf { it.isNotBlank() && it != "null" }
            val row = byClass[name] ?: TrainClassAvailability(name, 0, null, soldOut,
                sourceClassAr = sourceClass, coachAvailableSeats = emptyList())
            val fare = row.fareEgp ?: run {
                val raw = enrDigits(
                    route.optJSONObject("classesCostMap")
                        ?.optLenient(coach.optJSONObject("coachClass")?.optString("id") ?: "")
                        ?: coach.optLenient("cost"),
                )
                (raw as? Number)?.toLong()?.takeIf { it >= 0 }?.let { it / 100.0 }
            }
            byClass[name] = row.copy(seatsRemaining = row.seatsRemaining + seats, fareEgp = fare,
                sourceClassAr = row.sourceClassAr ?: sourceClass,
                coachAvailableSeats = row.coachAvailableSeats.orEmpty() + seats)
        }
        // Keep the verified timetable/booking row even if seats cannot be reconciled.
        // A missing class breakdown may still have an independent, official route/date total.
        // Conflicting complete class/aggregate readings or contradictory sold-out flags show no number.
        val printed = nonNegativeInt(step.optLenient("availableSeats"))
        val conflict = (completeClasses && printed != null && printed != sum) ||
            (soldOut && ((printed ?: 0) > 0 || sum > 0))
        val verifiedClasses = completeClasses && !conflict
        val aggregateSeats = if (!verifiedClasses && !conflict) printed else null
        val aggregateSoldOut = !verifiedClasses && !conflict && soldOut

        val departIso = step.optString("fromDate") ?: return null
        val arriveIso = step.optString("finishDate") ?: return null
        val departMs = runCatching { OffsetDateTime.parse(departIso).toInstant().toEpochMilli() }.getOrNull() ?: return null
        val arriveMs = runCatching { OffsetDateTime.parse(arriveIso).toInstant().toEpochMilli() }.getOrNull() ?: return null
        if (arriveMs <= departMs) return null
        val durationMin = nonNegativeInt(step.optLenient("duration"))
            ?: ((arriveMs - departMs) / 60_000).toInt()
        val classes = (if (verifiedClasses) byClass.values else emptyList()).sortedWith(
            compareBy(
                { EnrStations.CLASS_ORDER.indexOf(it.code).takeIf { i -> i >= 0 } ?: EnrStations.CLASS_ORDER.size },
                { it.code },
            ),
        )
        return Train(
            number = no, typeAr = null, from = from, to = to, date = date,
            departIso = departIso, arriveIso = arriveIso, durationMin = durationMin,
            classes = classes, totalSeats = if (verifiedClasses) sum else aggregateSeats ?: 0, onSale = true,
            aggregateSeats = aggregateSeats, aggregateSoldOut = aggregateSoldOut,
            source = SourceAttribution(
                labelAr = "الحجز الرسمي — السكة الحديد",
                url = EnrEndpoints.bookingLink(from, to, date),
                readAt = readAt,
            ),
        )
    }

    fun parseSeats(
        body: String, trainNumber: String, from: EnrStation, to: EnrStation,
        date: LocalDate, readAt: Instant, source: SourceAttribution,
    ): SeatAvailability = runCatching {
        val routes = JSONArray(body)
        if (routes.length() == 0) return SeatAvailability.NotFound(readAt, source)
        val step = routes.optJSONObject(0)?.optJSONArray("steps")?.optJSONObject(0)
            ?: return SeatAvailability.Unknown(readAt, "unexpected shape")
        val coaches = step.optJSONObject("train")?.optJSONArray("servicePoints")
            ?: return SeatAvailability.Unknown(readAt, "unexpected shape")
        if ((step.optJSONObject("train")?.optString("name") ?: "").trim() != trainNumber.trim()) {
            // The answer came back, but THIS train is not in it for this
            // sector/date: that is Uncertain (NotFound), never sold out.
            return SeatAvailability.NotFound(readAt, source)
        }
        if (!answerStationMatches(step.optJSONObject("from"), step.optLenient("fromId"), from) ||
            !answerStationMatches(step.optJSONObject("to"), step.optLenient("toId"), to)
        ) return SeatAvailability.Unknown(readAt, "segment unverified")
        if ((step.optString("fromDate") ?: "").take(10) != date.format(ISO_DATE)) {
            return SeatAvailability.Unknown(readAt, "date mismatch")
        }
        val byClass = linkedMapOf<String, TrainClassAvailability>()
        // Same flag as readTrain: ENR's own sold-out word for this journey, honoured only when it is true.
        val soldOut = step.optBoolean("noSeats", false)
        val costMap = routes.optJSONObject(0)?.optJSONObject("classesCostMap")
        for (i in 0 until coaches.length()) {
            val coach = coaches.optJSONObject(i) ?: continue
            val name = coach.optJSONObject("coachClass")?.optString("shortName") ?: continue
            val seats = nonNegativeInt(coach.optJSONObject("params")?.optLenient("seatCount"))
                ?: return SeatAvailability.Unknown(readAt, "bad seatCount")
            val sourceClass = coach.optJSONObject("coachClass")?.optJSONObject("localizationMap")
                ?.optString("ar")?.trim()?.takeIf { it.isNotBlank() && it != "null" }
            val row = byClass[name] ?: TrainClassAvailability(name, 0, null, soldOut,
                sourceClassAr = sourceClass, coachAvailableSeats = emptyList())
            val fare = row.fareEgp ?: run {
                val raw = enrDigits(costMap?.optLenient(coach.optJSONObject("coachClass")?.optString("id") ?: ""))
                (raw as? Number)?.toLong()?.takeIf { it >= 0 }?.let { it / 100.0 }
            }
            byClass[name] = row.copy(seatsRemaining = row.seatsRemaining + seats, fareEgp = fare,
                sourceClassAr = row.sourceClassAr ?: sourceClass,
                coachAvailableSeats = row.coachAvailableSeats.orEmpty() + seats)
        }
        val classes = byClass.values.sortedByDescending { it.seatsRemaining }
        if (classes.isEmpty()) return SeatAvailability.Unknown(readAt, "no classes")
        SeatAvailability.Known(classes, classes.sumOf { it.seatsRemaining }, readAt, source)
    }.getOrElse { SeatAvailability.Unknown(readAt, "bad json") }

    // ── Timetable ─────────────────────────────────────────────────────────────

    fun parseTimetable(body: String): List<TimetableTrip> = runCatching {
        val raw = JSONArray(body)
        val seen = mutableSetOf<String>()
        val trips = mutableListOf<TimetableTrip>()
        for (i in 0 until raw.length()) {
            val row = raw.optJSONObject(i) ?: continue
            val no = (row.optString("name") ?: "").trim()
            val startIso = row.optString("startDate") ?: ""
            val points = row.optJSONArray("points") ?: continue
            if (!no.matches(Regex("\\d{1,5}"))) continue
            if (runCatching { OffsetDateTime.parse(startIso) }.isFailure) continue
            if (points.length() < 2) continue
            val key = "$no|$startIso"
            if (!seen.add(key)) continue
            val clean = mutableListOf<TimetablePoint>()
            var readable = true
            for (j in 0 until points.length()) {
                val p = points.optJSONObject(j)
                if (p == null) { readable = false; break }
                val id = p.optLenient("id")?.toString() ?: ""
                val run = nonNegativeInt(p.optLenient("t"))
                val stand = nonNegativeInt(p.optLenient("st"))
                val dist = nonNegativeInt(p.optLenient("dist")) ?: 0
                if (id.isEmpty() || run == null || stand == null) { readable = false; break }
                clean += TimetablePoint(id, run, stand, dist)
            }
            if (readable) trips += TimetableTrip(no, startIso, clean)
        }
        trips
    }.getOrDefault(emptyList())
}

sealed interface TimetableResult {
    data class Ok(val trips: List<TimetableTrip>, val readAt: Instant) : TimetableResult
    data class Error(val readAt: Instant, val reason: String) : TimetableResult
}

data class TimetableTrip(val number: String, val startIso: String, val points: List<TimetablePoint>)

/** One timetable point: `t` = run minutes from the previous point, `st` = stand minutes here, `dist` = metres from the previous point (lets the tracker express progress as distance along the route even where station coordinates are missing). */
data class TimetablePoint(val stationId: String, val runMin: Int, val standMin: Int, val distanceFromPreviousMetres: Int = 0)

/**
 * Arrival/departure at every point, from the trip's own start. A point's departure
 * is its arrival plus its own `stand`. This is the only place a stop time is computed.
 */
fun TimetableTrip.stopTimes(): List<TrainStop> {
    val startMs = runCatching { OffsetDateTime.parse(startIso).toInstant().toEpochMilli() }.getOrNull()
        ?: return emptyList()
    var cursor = startMs
    return points.mapIndexed { index, point ->
        if (index > 0) cursor += point.runMin * 60_000L
        val arriveIso = Instant.ofEpochMilli(cursor).toString()
        cursor += point.standMin * 60_000L
        val departIso = Instant.ofEpochMilli(cursor).toString()
        TrainStop(
            stationId = point.stationId,
            station = EnrStations.findById(point.stationId),
            orderIndex = index,
            arriveIso = arriveIso,
            departIso = departIso,
            distanceFromPreviousMetres = point.distanceFromPreviousMetres,
            standMin = point.standMin,
        )
    }
}

/**
 * Every trip the railway runs between two stations on one day, from the timetable.
 * The booking answer stops listing a train once it is no longer on sale — on the
 * day itself that can be a third of the day — so these rows are how the screen
 * shows the whole day without inventing a price for the ones it cannot sell.
 */
fun timetableRouteTrips(trips: List<TimetableTrip>, fromId: String, toId: String): List<Train> {
    val out = mutableListOf<Train>()
    for (trip in trips) {
        val ids = trip.points.map { it.stationId }
        val start = ids.indexOf(fromId)
        val end = ids.indexOf(toId)
        if (start == -1 || end == -1 || end <= start) continue
        val times = trip.stopTimes()
        val board = times.getOrNull(start) ?: continue
        val alight = times.getOrNull(end) ?: continue
        val departMs = runCatching { OffsetDateTime.parse(board.departIso!!).toInstant().toEpochMilli() }.getOrNull() ?: continue
        val arriveMs = runCatching { OffsetDateTime.parse(alight.arriveIso!!).toInstant().toEpochMilli() }.getOrNull() ?: continue
        if (arriveMs <= departMs) continue
        val from = EnrStations.findById(fromId) ?: continue
        val to = EnrStations.findById(toId) ?: continue
        out += Train(
            number = trip.number, typeAr = null, from = from, to = to,
            date = LocalDate.parse(cairoStamp(board.departIso!!).take(10)),
            departIso = board.departIso!!, arriveIso = alight.arriveIso!!,
            durationMin = ((arriveMs - departMs) / 60_000).toInt(),
            classes = emptyList(), totalSeats = 0, onSale = false,
            stops = times.subList(start, end + 1),
            source = SourceAttribution(
                labelAr = "جدول السكة الحديد الرسمي",
                url = EnrEndpoints.BOOKING_PAGE,
                readAt = Instant.now(),
            ),
        )
    }
    return out
}

/**
 * The stops between two stations on a train already read from the booking answer,
 * or null. Accepted only when boarding departure AND alighting arrival both equal
 * the times the booking answer printed. A second trip that fits just as well means
 * we cannot say which one this is — then we say nothing.
 */
fun matchTripStops(
    trips: List<TimetableTrip>, train: Train, fromId: String, toId: String,
): List<TrainStop>? {
    val wantDepart = cairoStamp(train.departIso)
    val wantArrive = cairoStamp(train.arriveIso)
    if (wantDepart.isEmpty() || wantArrive.isEmpty()) return null
    val found = mutableListOf<List<TrainStop>>()
    for (trip in trips) {
        if (trip.number != train.number) continue
        val ids = trip.points.map { it.stationId }
        val start = ids.indexOf(fromId)
        val end = ids.indexOf(toId)
        if (start == -1 || end == -1 || end <= start) continue
        val times = trip.stopTimes()
        if (cairoStamp(times[start].departIso ?: "") != wantDepart) continue
        if (cairoStamp(times[end].arriveIso ?: "") != wantArrive) continue
        found += times.subList(start, end + 1)
    }
    return if (found.size == 1) found[0] else null
}
