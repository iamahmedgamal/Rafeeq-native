package eg.rafeeq.app.transit.bus

import eg.rafeeq.app.transit.MiniJson
import java.time.Instant

/**
 * SuperJet + Blue Bus, LIVE, direct from the device through the
 * Distribusion white-label search API — the same public API the
 * operators' own booking sites use.
 *
 * Handover 2026-12-10 (research, verified live the same night — and
 * re-verified by a direct read while writing this file, travel date
 * 2026-12-11):
 * - NO auth of any kind: no Authorization header, no cookies, no
 *   token. The OAuth flow in Distribusion's JS is for signed-in
 *   accounts only; anonymous search never touches it.
 * - The ONLY thing the search needs is `retailerPartnerNumber` — a
 *   public permanent retailer id, NOT a secret and NOT a credential:
 *   SuperJet 755737, BlueBus 928648. It does not change and it is not
 *   hidden; the operators' own public sites send it in the clear.
 * - Trips: GET /api/connections?departureCity=&arrivalCity=
 *   &departureDate=yyyy-MM-dd&pax=1&locale=en&currency=EGP
 *   &retailerPartnerNumber=. A station-level alternative
 *   (departureStation/arrivalStation) exists; the board uses the
 *   city-level search the handover verified (SuperJet Cairo→Alexandria
 *   returns 36 trips across its 4 Cairo stations in one answer).
 * - City codes are resolved live per code:
 *   GET /api/locations/{code}?type=city&locale=en answers
 *   {"code":"EGCAI","name":"Cairo","country_code":"EG"}.
 *   Verified: EGCAI = القاهرة, EGALE = الإسكندرية, EGHRG = الغردقة.
 * - Header: `Accept: application/json` only. Timeout 15 s. Called on
 *   demand only — no prefetch, no polling, no background refresh.
 * - Booking + payment stay a deep-link to the operator's own site
 *   (superjet.com.eg / booking.bluebus.com.eg) — out of scope.
 *
 * If Distribusion ever gates the endpoint (401/403), the repository
 * falls back to the handoff card for that operator ([BusError.Gated]
 * → [BusBoardState.Handoff]) — never to a number, never to a silent
 * empty board. Any other failure takes the normal snapshot fallback.
 */
object DistribusionEndpoints {
    const val BASE = "https://book.api.distribusion.com/api"
    const val SUPERJET_PARTNER = "755737"
    const val BLUEBUS_PARTNER = "928648"
    const val SUPERJET_BOOKING_SITE = "https://superjet.com.eg"
    const val BLUEBUS_BOOKING_SITE = "https://booking.bluebus.com.eg"

    fun partnerNumber(operator: String): String = when (operator) {
        BusOperatorIds.SUPERJET -> SUPERJET_PARTNER
        BusOperatorIds.BLUEBUS -> BLUEBUS_PARTNER
        else -> ""
    }

    fun bookingSite(operator: String): String = when (operator) {
        BusOperatorIds.SUPERJET -> SUPERJET_BOOKING_SITE
        BusOperatorIds.BLUEBUS -> BLUEBUS_BOOKING_SITE
        else -> ""
    }

    private val CITY_CODE = Regex("^[A-Z]{2}[A-Z]{3}$")

    /** City-level connections search. "" unless the operator, both city codes and the date are valid. */
    fun connectionsUrl(operator: String, fromCity: String, toCity: String, dateIso: String): String {
        val partner = partnerNumber(operator)
        if (partner.isEmpty() || !CITY_CODE.matches(fromCity) || !CITY_CODE.matches(toCity) ||
            fromCity == toCity || !isIsoDate(dateIso)
        ) return ""
        return "$BASE/connections?departureCity=$fromCity&arrivalCity=$toCity&departureDate=$dateIso" +
            "&pax=1&locale=en&currency=EGP&retailerPartnerNumber=$partner"
    }

    /** One city, resolved live. "" unless the code is a 5-letter city code. */
    fun cityUrl(code: String): String =
        if (CITY_CODE.matches(code)) "$BASE/locations/$code?type=city&locale=en" else ""
}

class DistribusionApi(private val http: BusHttp = UrlConnectionBusHttp()) {

    suspend fun readTrips(operator: String, fromCity: String, toCity: String, dateIso: String): BusTripsResult {
        val readAt = Instant.now()
        val url = DistribusionEndpoints.connectionsUrl(operator, fromCity, toCity, dateIso)
        val bookUrl = DistribusionEndpoints.bookingSite(operator)
        if (url.isEmpty() || bookUrl.isEmpty()) {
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
            DistribusionNormalizers.normalizeDistribusionTrips(MiniJson.parse(resp.body), operator, dateIso)
        }.getOrNull() ?: return BusTripsResult.Failed(operator, BusError.UpstreamUnreadable, readAt, url, bookUrl)
        return BusTripsResult.Ok(operator, trips, readAt, url, bookUrl)
    }

    /** Resolves one city code to (code, English name), live. Null when the code is bad or the answer is not a city. */
    suspend fun readCity(code: String): Pair<String, String>? {
        val url = DistribusionEndpoints.cityUrl(code)
        if (url.isEmpty()) return null
        val resp = http.get(url) ?: return null
        if (resp.status !in 200..299) return null
        return runCatching {
            DistribusionNormalizers.normalizeDistribusionCity(MiniJson.parse(resp.body), code)
        }.getOrNull()
    }
}
