package eg.rafeeq.app.transit.liveseats

import eg.rafeeq.app.transit.bus.BusOperatorIds
import eg.rafeeq.app.transit.bus.normaliseBusPlaceName
import java.time.LocalDate

/**
 * HighJet live seats — public API, no account, no token.
 *
 * VERIFIED (Instinct live + one re-verification call 2026-12-11,
 * route_id=3, 2026-12-13):
 * - GET https://new.highjet-eg.com/api/trips.php?date=yyyy-MM-dd&route_id=3
 *   -> {"data":[{id, trip_name, trip_date, departure_time, arrival_time,
 *      route_name, route_id, currency_code, base_price, two_way_price,
 *      available_seats, status, boarding_stop_name, alighting_stop_name,
 *      fare_bands:[...], seat_category_adjustments:[...]}]}
 *   Example row: trip_name "C - H - 12 AM", route_name "cairo hurghada",
 *   base_price 425 EGP, available_seats 45, status "scheduled".
 * - Only 3 routes exist, all Cairo-Hurghada. Re-verified live
 *   2026-12-17 (routes.php + trips.php, date 2026-12-20): route 3
 *   "cairo hurghada" (00:00, 45 seats) AND route 6 "Cairo Hurghada 1"
 *   (14:00, 45 seats) both run Cairo->Hurghada, so asking route 3
 *   alone silently drops the afternoon bus; route 1 "Hurghada cairo"
 *   is the reverse (0 rows on 2026-12-18..21 — answered empty, which
 *   is honest, not a verdict). Every other pair resolves to no route
 *   ids (honest no-live-board + booking link), never a guessed id.
 * - A non-numeric route_id is IGNORED by their server and answers
 *   every trip that day, so the picker city name must never reach
 *   the URL: the source resolves ids from the names itself.
 * - fare_bands prices in the verified answer were 3/2/1 (not EGP
 *   fares) so they are never read; fare = base_price only.
 * - status other than "scheduled" rows are dropped, not displayed
 *   with a count (a cancelled trip's seats are not inventory).
 */
object HighJetLiveEndpoints {
    const val BASE = "https://new.highjet-eg.com/api"
    const val BOOKING_SITE = "https://new.highjet-eg.com"

    fun tripsUrl(routeId: String, date: LocalDate): String =
        "$BASE/trips.php?date=$date&route_id=$routeId"
}

object HighJetRoutes {
    /** Verified route ids only. Key = normalised "from>to" picker names. */
    private val VERIFIED = mapOf(
        // normalised keys: ة→ه. Two routes run this direction (3 + 6).
        "القاهره>الغردقه" to listOf("3", "6"),
        "cairo>hurghada" to listOf("3", "6"),
        "الغردقه>القاهره" to listOf("1"),
        "hurghada>cairo" to listOf("1"),
    )

    fun routeIdsFor(fromName: String, toName: String): List<String> {
        val key = "${normaliseBusPlaceName(fromName)}>${normaliseBusPlaceName(toName)}"
        return VERIFIED[key] ?: emptyList()
    }

    fun routeIdFor(fromName: String, toName: String): String? =
        routeIdsFor(fromName, toName).firstOrNull()
}

object HighJetLiveNormalizers {

    /**
     * trips.php payload -> trips. available_seats missing = uncertain
     * (null), 0 = sold out. Departure/arrival are wall-clock times on
     * the requested date; combined with trip_date's day when present.
     */
    fun parseTrips(payload: Any?, date: LocalDate, fromName: String, toName: String): List<LiveTrip> {
        val rows = lsList(lsMap(payload)?.get("data")) ?: lsList(payload) ?: return emptyList()
        val trips = ArrayList<LiveTrip>()
        for (raw in rows) {
            val row = lsMap(raw) ?: continue
            val status = lsText(row["status"])
            // Like the primary board, require the trip's own published day. A request parameter is not a receipt.
            if (lsText(row["trip_date"]).take(10) != date.toString()) continue
            if (status.isNotEmpty() && !status.equals("scheduled", ignoreCase = true)) continue
            val seats = lsSeats(row["available_seats"])
            val departTime = lsText(row["departure_time"])
            if (seats == null && departTime.isEmpty()) continue
            trips += LiveTrip(
                id = "highjet:${lsText(row["id"])}",
                operator = BusOperatorIds.HIGHJET,
                departAt = combine(date, departTime),
                arriveAt = combine(date, lsText(row["arrival_time"])),
                className = lsText(row["trip_name"]).ifEmpty { null },
                fromName = lsText(row["boarding_stop_name"]).ifEmpty { fromName },
                toName = lsText(row["alighting_stop_name"]).ifEmpty { toName },
                fareEgp = lsFare(row["base_price"]),
                seatsLeft = seats,
                seatsTotal = null, // answer carries no capacity; never invented
                bookingUrl = HighJetLiveEndpoints.BOOKING_SITE,
            )
            if (trips.size >= 80) break
        }
        return trips.sortedBy { it.departAt ?: "9999" }
    }

    private fun combine(date: LocalDate, time: String): String? {
        val t = time.trim()
        if (!Regex("""\d{2}:\d{2}(:\d{2})?""").matches(t)) return null
        return "${date}T${if (t.length == 5) "$t:00" else t}"
    }
}

/**
 * Wiring injects HTTP GET -> MiniJson. The board passes picker city
 * NAMES as [fromId]/[toId] (same as every other operator board), so
 * the verified route ids are resolved here from those names — a city
 * name in the route_id parameter is ignored by their server and
 * answers every trip that day, which would dress Cairo-Hurghada
 * buses in whatever pair the person asked about. An unmapped pair
 * makes no request and answers empty (no live board + booking link).
 */
class HighJetLiveSeatsSource(
    private val getJson: suspend (String) -> Any?,
    private val fromName: () -> String = { "" },
    private val toName: () -> String = { "" },
) : LiveSeatsSource {
    override val operator = BusOperatorIds.HIGHJET
    override val bookingUrl = HighJetLiveEndpoints.BOOKING_SITE

    override suspend fun fetch(fromId: String, toId: String, date: LocalDate): List<LiveTrip>? {
        val routeIds = HighJetRoutes.routeIdsFor(fromName(), toName())
        if (routeIds.isEmpty()) return emptyList()
        val trips = ArrayList<LiveTrip>()
        var answered = false
        for (routeId in routeIds) {
            val payload = getJson(HighJetLiveEndpoints.tripsUrl(routeId, date)) ?: continue
            answered = true
            trips += HighJetLiveNormalizers.parseTrips(payload, date, fromName(), toName())
        }
        if (!answered) return null
        return trips.distinctBy { it.id }.sortedBy { it.departAt ?: "9999" }
    }
}
