package eg.rafeeq.app.transit.liveseats

import eg.rafeeq.app.i18n.TransitServicesChrome
import eg.rafeeq.trains.EnrStations
import java.time.LocalDate

/**
 * ENR (Egyptian National Railways) live seats — official booking API,
 * no account, no token.
 *
 * VERIFIED (Instinct live + one verification call 2026-12-11,
 * Cairo -> Alexandria 2026-12-13, 36 trains):
 * GET https://obs.enr.gov.eg/api/v1/tickets/search
 *   ?from=<stationId>&to=<stationId>&departureDate=YYYY-MM-DD
 *   &project=enr&skip_places_information=true
 * (skip_places_information cuts 1.6MB -> ~354KB; still heavy, cache hard.)
 * Answer: top-level list of {steps:[step]}; step fields verified:
 * availableSeats (int, real remaining), standAvailableSeats,
 * fromDate/finishDate ("2026-12-13T04:00:00.000+02:00"), duration,
 * train{name}, from/to {localizationMap{ar,en}}, startingPrice,
 * faresMap (EMPTY in the verified answer), noSeats.
 * Instinct reported classesCostMap per train; it was ABSENT in the
 * verification answer, so per-class fares are read only when present
 * and never derived. The unit IS piastres, confirmed 2026-12-20: a live
 * Cairo-Alexandria GA 2 coach carries cost 6500 and AC 3 carries 9000, and
 * the published tariff for ثالثة تهوية and ثالثة مكيفة is 65 and 90 EGP — two
 * independent matches, so cost / 100 is the fare in EGP (see EnrApi).
 *
 * Stations: only 39 bookable online per Instinct (38 in the bundled
 * EnrStations catalogue + fare-zone excluded there). A station outside
 * the catalogue has no id: the screen shows the official booking link
 * and an honest no-online-booking state, never a guessed id.
 * Station ids are 18-digit strings — NEVER parse as numbers.
 */
object EnrLiveEndpoints {
    const val BASE = "https://obs.enr.gov.eg/api/v1"
    const val BOOKING_SITE = "https://obs.enr.gov.eg"
    const val STATIONS = "$BASE/serviceTripPoints/stations?type=0&usedInTrips=true"

    fun searchUrl(fromStationId: String, toStationId: String, date: LocalDate): String =
        "$BASE/tickets/search?from=$fromStationId&to=$toStationId" +
            "&departureDate=$date&project=enr&skip_places_information=true"
}

object EnrLiveNormalizers {

    /** Bookable check against the bundled catalogue (exact id). */
    fun isBookable(stationId: String): Boolean = EnrStations.findById(stationId) != null

    /** Picker name -> bookable station id, or null = no online booking for that name. */
    fun stationIdForPickerName(name: String): String? = EnrStations.findByName(name)?.id

    private fun wallClock(raw: String): String? {
        val v = raw.trim()
        return if (v.length >= 19 && v[10] == 'T') v.substring(0, 19) else null
    }

    /**
     * Search payload -> trips with real counts. Multi-step itineraries
     * keep the FIRST step's seats only when single-step; a multi-step
     * row's binding constraint is the minimum across steps (a seat must
     * exist on every leg) — labelled by that minimum, never summed.
     * Rows without a usable departure are dropped, not invented.
     */
    fun parseSearch(payload: Any?, date: String, fromName: String, toName: String): List<LiveTrip> {
        val rows = lsList(payload) ?: return emptyList()
        val trips = ArrayList<LiveTrip>()
        for (raw in rows) {
            val steps = lsList(lsMap(raw)?.get("steps"))?.mapNotNull { lsMap(it) }.orEmpty()
            if (steps.isEmpty()) continue
            val first = steps.first()
            val departAt = wallClock(lsText(first["fromDate"])) ?: continue
            if (!departAt.startsWith(date)) continue
            val arriveAt = wallClock(lsText(steps.last()["finishDate"]))
            val seatCounts = steps.map { lsSeats(it["availableSeats"]) }
            val seats = if (seatCounts.any { it == null }) null else seatCounts.filterNotNull().minOrNull()
            // ENR's field is standAvailableSeats (see the contract above); reading only availableStanding left it blank.
            // Standing places travel the same way: the binding constraint is the smallest across the legs.
            val standingCounts = steps.map { lsSeats(it["standAvailableSeats"] ?: it["availableStanding"]) }
            val standing = if (standingCounts.any { it == null }) null else standingCounts.filterNotNull().minOrNull()
            val trainName = lsText(lsMap(first["train"])?.get("name"))
            val classFares = lsMap(first["classesCostMap"])
            val cheapestClassFare = classFares?.values?.mapNotNull { lsFare(it) }?.minOrNull()
            trips += LiveTrip(
                id = "enr:${trainName.ifEmpty { departAt }}@$departAt",
                operator = "enr",
                departAt = departAt,
                arriveAt = arriveAt,
                className = if (trainName.isNotEmpty()) TransitServicesChrome.tr("قطار {name}", mapOf("name" to trainName)) else null,
                fromName = stationAr(first["from"]).ifEmpty { fromName },
                toName = stationAr(steps.last()["to"]).ifEmpty { toName },
                fareEgp = cheapestClassFare,
                seatsLeft = seats,
                seatsTotal = null,
                standingLeft = standing,
                bookingUrl = EnrLiveEndpoints.BOOKING_SITE,
            )
            if (trips.size >= 80) break
        }
        return trips.sortedBy { it.departAt }
    }

    private fun stationAr(value: Any?): String {
        val loc = lsMap(lsMap(value)?.get("localizationMap"))
        return lsText(loc?.get("ar"))
    }
}

/** Wiring injects HTTP: GET url -> parsed JSON (MiniJson), null/throw on failure, Blocked on 403/429. */
class EnrLiveSeatsSource(
    private val getJson: suspend (String) -> Any?,
    private val fromName: () -> String = { "" },
    private val toName: () -> String = { "" },
) : LiveSeatsSource {
    override val operator = "enr"
    override val bookingUrl = EnrLiveEndpoints.BOOKING_SITE

    override suspend fun fetch(fromId: String, toId: String, date: LocalDate): List<LiveTrip>? {
        if (!EnrLiveNormalizers.isBookable(fromId) || !EnrLiveNormalizers.isBookable(toId)) return null
        val payload = getJson(EnrLiveEndpoints.searchUrl(fromId, toId, date)) ?: return null
        return EnrLiveNormalizers.parseSearch(payload, date.toString(), fromName(), toName())
    }
}
