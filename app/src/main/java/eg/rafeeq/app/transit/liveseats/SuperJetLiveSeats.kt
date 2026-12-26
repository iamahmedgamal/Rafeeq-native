package eg.rafeeq.app.transit.liveseats

import eg.rafeeq.app.transit.MiniJson
import eg.rafeeq.app.transit.bus.BusOperatorIds
import eg.rafeeq.app.transit.bus.DistribusionEndpoints
import eg.rafeeq.app.transit.bus.SuperJetCity
import eg.rafeeq.app.transit.bus.SuperJetOwnEndpoints
import eg.rafeeq.app.transit.bus.SuperJetStation
import eg.rafeeq.app.transit.bus.normaliseBusPlaceName
import java.time.Instant
import java.time.LocalDate

/**
 * SuperJet live seats on the shared [LiveSeatsSource] contract — the third operator next to GoBus and High Jet.
 *
 * VERIFIED CONTRACT (Instinct live reads, 2026-12-12, no account and no token):
 * - GET /api/cities answers 17 cities / 56 stations. City ids (19, 20, ...) are NOT station ids; search-trips
 *   takes station ids only, so a city-level picker has to be expanded to its stations before asking.
 * - GET /api/booking/search-trips?station_from_id=&station_to_id=&date=YYYY-MM-DD answers trips with
 *   available_seats, price, degree and tripTime.
 * - /api/booking/trip-details answers 401 without an account: there is no public seat map, so no seat number is
 *   ever shown here and none is invented.
 *
 * THE FOUR RULES THIS FILE EXISTS FOR (each one measured, not assumed):
 * 1. The unit is a STATION PAIR, not a city pair. القاهرة has 14 stations; asking one station per city missed the
 *    whole القاهرة→الغردقة line from المطار (1), رمسيس (3) and الترجمان (4) while عبدالمنعم رياض (5) answered
 *    three trips. So a city pair expands to every station pair and each pair is asked on its own.
 * 2. The SAME trip answers from several boarding stations with the same id and a different tripTime. Trips are
 *    therefore grouped by trip_id and the boarding stations are kept as a list; the trip departs at the earliest
 *    of them. Presenting one row per answer would show the same bus three times.
 * 3. Directions are asymmetric. القاهرة(3)→الإسكندرية(7) answers zero while عبدالمنعم رياض(5)→محرم بك(7) answers
 *    thirteen, so an empty answer is never cached as "this route does not run" (the engine already refuses to
 *    cache empty; this file never turns empty into a verdict either).
 * 4. The published window is about 30 days: a date 30 days out answers trips, 90 days out answers zero. Past the
 *    window no request is sent at all, so the screen cannot read a closed window as "sold out".
 *
 * NOT READ ON PURPOSE: timeInMinutes (15 for القاهرة→شرم and 60 for القاهرة→الإسكندرية — it is not a duration),
 * and trip-details (401). Prices are EGP, not piastres.
 */

/** One boarding station of one trip. [departAt] is "yyyy-MM-ddTHH:mm:ss" wall clock. */
data class SuperJetBoardingOption(
    val stationId: String,
    val stationName: String,
    val departAt: String,
    val seatsLeft: Int?,
    val fareEgp: Double?,
)

/**
 * One bus, after grouping the answers by trip_id. [seatsLeft] is the count only when every boarding station
 * agreed on it; two stations of the same bus disagreeing is not a number this app will pick a winner for.
 */
data class SuperJetTrip(
    val tripId: String,
    val date: String,
    val className: String?,
    val degreeId: String,
    val busType: String,
    val fareEgp: Double?,
    val roundTripEgp: Double?,
    val fromCity: String,
    val toCity: String,
    val toStation: String,
    val toStationId: String,
    val seatsLeft: Int?,
    val boarding: List<SuperJetBoardingOption>,
) {
    /** Earliest boarding across the stations: the hour the bus actually leaves its first stop. */
    val firstDepartAt: String? get() = boarding.minOfOrNull { it.departAt }

    /** The fare a person pays boarding at [firstDepartAt]; null when the answer carried none. */
    val firstFareEgp: Double? get() = boarding.minByOrNull { it.departAt }?.fareEgp ?: fareEgp

    fun toLiveTrip(fromName: String, toName: String): LiveTrip = LiveTrip(
        id = "superjet:$tripId",
        operator = BusOperatorIds.SUPERJET,
        departAt = firstDepartAt,
        arriveAt = null,          // this API publishes no arrival time; none is computed
        className = className,
        fromName = boarding.minByOrNull { it.departAt }?.stationName ?: fromName,
        toName = toStation.ifEmpty { toName },
        fareEgp = firstFareEgp,
        seatsLeft = seatsLeft,
        seatsTotal = null,        // the answer carries no total
        bookingUrl = DistribusionEndpoints.SUPERJET_BOOKING_SITE,
    )
}

/** The 30-day window and the two cache lifetimes the source was measured with. */
object SuperJetWindow {
    const val MAX_DAYS_AHEAD = 30L
    const val NEAR_WINDOW_MS = 10 * 60 * 1000L
    const val FAR_WINDOW_MS = 60 * 60 * 1000L

    fun withinWindow(date: LocalDate, today: LocalDate): Boolean =
        !date.isBefore(today) && !date.isAfter(today.plusDays(MAX_DAYS_AHEAD))

    /** Today and tomorrow are read again after ten minutes; the rest of the window after an hour. */
    fun windowMs(date: LocalDate, today: LocalDate): Long = when (date) {
        today, today.plusDays(1) -> NEAR_WINDOW_MS
        else -> FAR_WINDOW_MS
    }
}

object SuperJetLiveNormalizers {

    /** "2026-12-13 05:30:00" -> "2026-12-13T05:30:00"; anything else null. */
    fun wallClock(raw: String): String? {
        val v = raw.trim().replace(' ', 'T')
        return when {
            v.length >= 19 && v[10] == 'T' -> v.substring(0, 19)
            v.length == 16 && v[10] == 'T' -> "$v:00"
            else -> null
        }
    }

    /**
     * search-trips payload -> one entry per answer row (one boarding station each), on the verified field names.
     * A row with no usable tripTime is dropped rather than printed at a made-up hour, and only the asked day
     * survives. status=false is the station-rejected answer («المحطة غير موجودة») and is treated as no rows:
     * the sweep then simply finds nothing at that station, which is the truth of that answer.
     */
    fun parseRows(
        payload: Any?,
        date: String,
        fromCityName: String,
        toCityName: String,
        fromStation: SuperJetStation? = null,
        toStation: SuperJetStation? = null,
    ): List<SuperJetTrip> {
        val root = lsMap(payload) ?: return emptyList()
        if (root["status"] == false) return emptyList()
        val rows = lsList(root["data"]) ?: return emptyList()
        val out = ArrayList<SuperJetTrip>()
        for (raw in rows) {
            val row = lsMap(raw) ?: continue
            val tripId = lsText(row["id"])
            if (tripId.isEmpty()) continue
            val departAt = wallClock(lsText(row["tripTime"])) ?: continue
            if (!departAt.startsWith(date)) continue
            val tripDate = lsText(row["tripDate"])
            if (tripDate.isNotEmpty() && tripDate != date) continue
            val seats = lsSeats(row["available_seats"])
            val fare = lsFare(row["price"])
            val stationId = lsText(row["from_station_id"]).ifEmpty { fromStation?.id.orEmpty() }
            val stationName = lsText(row["fromStation"]).ifEmpty { fromStation?.name.orEmpty() }
            out += SuperJetTrip(
                tripId = tripId,
                date = date,
                className = lsText(row["degree"]).ifEmpty { lsText(row["bus_type"]).ifEmpty { null } },
                degreeId = lsText(row["degree_id"]),
                busType = lsText(row["bus_type"]),
                fareEgp = fare,
                roundTripEgp = lsFare(row["round_price"]),
                fromCity = lsText(row["fromCity"]).ifEmpty { fromCityName },
                toCity = lsText(row["toCity"]).ifEmpty { toCityName },
                toStation = lsText(row["toStation"]).ifEmpty { toStation?.name.orEmpty() },
                toStationId = lsText(row["to_station_id"]).ifEmpty { toStation?.id.orEmpty() },
                seatsLeft = seats,
                boarding = listOf(
                    SuperJetBoardingOption(
                        stationId = stationId,
                        stationName = stationName,
                        departAt = departAt,
                        seatsLeft = seats,
                        fareEgp = fare,
                    )
                ),
            )
        }
        return out
    }

    /**
     * Rows from several station pairs -> one entry per trip_id, boarding stations as a list sorted by hour.
     * The seat count survives only when every boarding station of that bus gave the same number; a disagreement
     * becomes null (uncertain) instead of a number this app would have had to choose.
     */
    fun mergeBoarding(rows: List<SuperJetTrip>): List<SuperJetTrip> {
        if (rows.isEmpty()) return emptyList()
        val order = LinkedHashMap<String, MutableList<SuperJetTrip>>()
        for (row in rows) order.getOrPut(row.tripId) { ArrayList() }.add(row)
        val merged = ArrayList<SuperJetTrip>(order.size)
        for ((_, group) in order) {
            val first = group.first()
            val options = group
                .flatMap { it.boarding }
                .sortedBy { it.departAt }
                .distinctBy { it.stationId.ifEmpty { it.departAt } }
            // A missing count, or disagreement even across duplicate station responses, is uncertain.
            val counts = group.flatMap { it.boarding }.map { it.seatsLeft }.distinct()
            val seats = counts.singleOrNull()
            merged += first.copy(
                seatsLeft = seats,
                boarding = options,
            )
        }
        return merged.sortedBy { it.firstDepartAt ?: "9999" }
    }

    /** Merged trips -> the board rows the screen renders. */
    fun toLiveTrips(trips: List<SuperJetTrip>, fromName: String, toName: String): List<LiveTrip> =
        trips.map { it.toLiveTrip(fromName, toName) }

    /**
     * One index row per boarding station, in the shape the transport index stores (the same shape the 2026-12-12
     * snapshot was handed over in): operator, trip_id, date, time, both cities and stations with their ids,
     * degree and degree_id, bus_type, price_egp, round_price_egp, available_seats.
     */
    fun indexRow(trip: SuperJetTrip, option: SuperJetBoardingOption): Map<String, Any?> = linkedMapOf(
        "operator" to "superjet",
        "trip_id" to numericOrText(trip.tripId),
        "date" to trip.date,
        "time" to option.departAt.replace('T', ' '),
        "from_city" to trip.fromCity,
        "from_station" to option.stationName,
        "from_station_id" to numericOrText(option.stationId),
        "to_city" to trip.toCity,
        "to_station" to trip.toStation,
        "to_station_id" to numericOrText(trip.toStationId),
        "degree" to trip.className,
        "degree_id" to numericOrText(trip.degreeId),
        "bus_type" to trip.busType.ifEmpty { null },
        "price_egp" to option.fareEgp,
        "round_price_egp" to trip.roundTripEgp,
        "available_seats" to option.seatsLeft,
    )

    fun indexRows(trips: List<SuperJetTrip>): List<Map<String, Any?>> =
        trips.flatMap { trip -> trip.boarding.map { indexRow(trip, it) } }

    /** The whole handover document: the rows plus the day and the source they were read from. */
    fun indexDocument(trips: List<SuperJetTrip>, date: String, fetchedAt: String): Map<String, Any?> = linkedMapOf(
        "source" to SuperJetOwnEndpoints.SEARCH_TRIPS,
        "fetched_at" to fetchedAt,
        "date" to date,
        "count" to indexRows(trips).size,
        "trips" to indexRows(trips),
    )

    fun indexJson(trips: List<SuperJetTrip>, date: String, fetchedAt: String): String =
        MiniJson.write(indexDocument(trips, date, fetchedAt))

    private fun numericOrText(raw: String): Any? = when {
        raw.isEmpty() -> null
        raw.all { it in '0'..'9' } && raw.length <= 12 -> raw.toLongOrNull() ?: raw
        else -> raw
    }
}

/**
 * Which station pairs to ask for one city pair. The catalogue order is kept (it is the operator's own order) and
 * the list is capped, because every pair is one HTTP call with a pause between calls: an uncapped القاهرة→سوهاج
 * pair is 14 x 11 = 154 calls, which is a sweep, not a screen.
 */
object SuperJetStationPairs {
    const val MAX_PAIRS = 20

    fun cityById(cities: List<SuperJetCity>, id: String): SuperJetCity? {
        val key = id.trim().removePrefix("sj-city:")
        return cities.firstOrNull { it.id == key }
    }

    fun cityByName(cities: List<SuperJetCity>, name: String): SuperJetCity? {
        val key = normaliseBusPlaceName(name)
        if (key.isEmpty()) return null
        return cities.firstOrNull { normaliseBusPlaceName(it.name) == key }
    }

    /** A picker value is either a city id (optionally «sj-city:19») or a city name; both resolve here. */
    fun resolveCity(cities: List<SuperJetCity>, token: String): SuperJetCity? =
        cityById(cities, token) ?: cityByName(cities, token)

    /**
     * Every station pair of the city pair, in the diagonal order the cap reads, before the cap — so a sweep can
     * say whether the cap left part of the route unasked (review, 22 Dec: the board used to look whole).
     */
    fun allPairs(
        cities: List<SuperJetCity>,
        fromToken: String,
        toToken: String,
    ): List<Pair<SuperJetStation, SuperJetStation>> {
        val from = resolveCity(cities, fromToken) ?: return emptyList()
        val to = resolveCity(cities, toToken) ?: return emptyList()
        if (from.id == to.id) return emptyList()
        val froms = from.stations.filter { it.id.isNotEmpty() }
        val tos = to.stations.filter { it.id.isNotEmpty() }
        // Diagonal order, not row-major (review, 22 Dec): the cap used to be applied while walking the grid row by
        // row, so a 14-station city asked against a 4-station one spent all 20 calls on the first five origin
        // stations and never asked the rest. The missing departures are exactly the ones that board at the stations
        // nobody asked about (Ramses, Torgoman, Abdel Moneim Riad), and the board still looked whole. Sorting by the
        // sum of the two indices spreads the calls across BOTH lists before the cap bites.
        return froms.flatMap { a -> tos.map { b -> a to b } }
            .sortedBy { (a, b) -> froms.indexOf(a) + tos.indexOf(b) }
    }

    fun pairs(
        cities: List<SuperJetCity>,
        fromToken: String,
        toToken: String,
        maxPairs: Int = MAX_PAIRS,
    ): List<Pair<SuperJetStation, SuperJetStation>> = allPairs(cities, fromToken, toToken).take(maxPairs)
}

/**
 * SuperJet on the shared live-seats contract. [getJson] is the app HTTP layer (null on failure, throws
 * [LiveSeatsBlockedException] on 403/429); [cities] supplies the station catalogue, fetched once by the wiring.
 *
 * Politeness follows the measured pace: one call at a time with [paceMs] between calls (1.2s, inside the 1-1.5s
 * band that read 30 pairs in 80 seconds without a 429). A pair that fails is skipped and the rest of the sweep
 * continues; only a sweep where every pair failed reports a failure, so one bad station cannot empty the board.
 */
class SuperJetLiveSeatsSource(
    private val getJson: suspend (String) -> Any?,
    private val cities: suspend () -> List<SuperJetCity>?,
    private val fromCityName: () -> String = { "" },
    private val toCityName: () -> String = { "" },
    private val pause: suspend (Long) -> Unit = { kotlinx.coroutines.delay(it) },
    private val paceMs: Long = PACE_MS,
    private val maxPairs: Int = SuperJetStationPairs.MAX_PAIRS,
    // Cairo, not the device zone (review, 22 Dec): the engine dates every trip in CAIRO_ZONE, so a phone in a
    // zone ahead of Cairo had "today" equal to Cairo's tomorrow between midnight and Cairo midnight - the
    // picker offered a date the window check then rejected, and the board read as "no trips".
    private val today: () -> LocalDate = { LocalDate.now(java.time.ZoneId.of("Africa/Cairo")) },
) : LiveSeatsSource {
    override val operator: String = BusOperatorIds.SUPERJET
    override val bookingUrl: String = DistribusionEndpoints.SUPERJET_BOOKING_SITE

    /** Ten minutes for today and tomorrow, an hour for the rest of the window. */
    override fun liveWindowMs(date: LocalDate, now: Instant): Long =
        SuperJetWindow.windowMs(date, today())

    override suspend fun fetch(fromId: String, toId: String, date: LocalDate): List<LiveTrip>? {
        if (fromId.isBlank() || toId.isBlank()) return null
        if (!SuperJetWindow.withinWindow(date, today())) return emptyList()
        val catalog = cities() ?: return null
        val everyPair = SuperJetStationPairs.allPairs(catalog, fromId, toId)
        val pairs = everyPair.take(maxPairs)
        if (pairs.isEmpty()) return null
        // What the cap left out, and what the sweep could not get answered, is the board's own «partial» fact.
        val unasked = everyPair.size > pairs.size

        val rows = ArrayList<SuperJetTrip>()
        var answered = 0
        for ((index, pair) in pairs.withIndex()) {
            if (index > 0 && paceMs > 0) pause(paceMs)
            val payload = try {
                getJson(SuperJetOwnEndpoints.searchUrl(pair.first.id, pair.second.id, date))
            } catch (e: LiveSeatsBlockedException) {
                throw e
            } catch (e: kotlinx.coroutines.CancellationException) {
                // A cancelled sweep is not a failed pair (review, 22 Dec): swallowing it kept the loop running
                // after the screen left, and let the caller read a fake outcome instead of unwinding.
                throw e
            } catch (e: Exception) {
                null
            }
            if (payload == null) continue
            answered += 1
            rows += SuperJetLiveNormalizers.parseRows(
                payload = payload,
                date = date.toString(),
                fromCityName = fromCityName(),
                toCityName = toCityName(),
                fromStation = pair.first,
                toStation = pair.second,
            )
        }
        if (answered == 0) return null
        val merged = SuperJetLiveNormalizers.mergeBoarding(rows)
        val trips = SuperJetLiveNormalizers.toLiveTrips(merged, fromCityName(), toCityName())
        // Unasked pairs or failed ones: the rows are real, the board is not whole, and it says so.
        val incomplete = unasked || answered < pairs.size
        return if (incomplete) trips.map { it.copy(partial = true) } else trips
    }

    companion object {
        const val PACE_MS = 1_200L
    }
}
