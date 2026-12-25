package eg.rafeeq.app.transit.bus

import eg.rafeeq.app.i18n.LanesChrome
import java.time.Instant
import java.time.LocalDate

/**
 * Operator providers — the ONE seam the board, the ViewModel and the
 * screens talk to. A provider is either LIVE (trips/places/seats read
 * straight from the company's own API) or HANDOFF (no public API: the
 * card states the honest reason and offers the company's own booking
 * site instead of a made-up number).
 *
 * FOUR LIVE operators:
 * - GoBus + High Jet: their own public endpoints, no auth
 *   (see BusApi.kt).
 * - SuperJet + Blue Bus: the Distribusion white-label search API —
 *   the same public API the operators' own booking sites use, no auth,
 *   only the public permanent retailerPartnerNumber (SuperJet 755737,
 *   BlueBus 928648). See DistribusionApi.kt. Booking/payment stay a
 *   deep-link to the operator's own site.
 *
 * THE SWAP SEAM: a provider is replaced by registering a different
 * [BusOperatorProvider] under the SAME id in [BusOperators.ALL]. The
 * ViewModel picks providers by id, the screens render by
 * [BusOperatorKind], and the fallback + booking-link behaviour is
 * per-provider — no screen is ever rewritten to swap a source.
 * The live Distribusion providers already use this seam in reverse:
 * if Distribusion ever gates the endpoint (401/403), the repository
 * renders that operator's HANDOFF card ([BusBoardState.Handoff])
 * instead of live numbers.
 *
 * What is NOT here, deliberately:
 * - No seat map for SuperJet/BlueBus: none exists on the public
 *   surface (seat choice lives inside checkout).
 * - No `/api/connections/vacancy` call: it is route-level only
 *   (departureTime is ignored), so it must never be presented as a
 *   per-trip verification.
 * - No CheckMyBus scrape, no White Bus form scrape, no Distribusion
 *   partnership: all three are out of scope per the task.
 */

/** What the board asks an operator for. */
interface BusOperatorProvider {
    val descriptor: BusOperatorDescriptor
    suspend fun places(api: BusApi): BusPlacesResult
    suspend fun trips(api: BusApi, from: BusPlace, to: BusPlace, date: LocalDate): BusTripsResult
    suspend fun seats(api: BusApi, trip: BusTrip): BusSeatMapResult
    /** The booking deep-link for one trip (live operators), or the handoff booking URL (handoff operators). */
    fun bookUrl(from: BusPlace?, to: BusPlace?, date: LocalDate?): String
}

private class LiveGoBusProvider : BusOperatorProvider {
    override val descriptor = BusOperatorDescriptor(
        id = BusOperatorIds.GOBUS, nameAr = "جو باص", kind = BusOperatorKind.LIVE,
        siteUrl = BusEndpoints.GOBUS_SITE,
    )
    override suspend fun places(api: BusApi): BusPlacesResult = api.readBusPlaces(BusOperatorIds.GOBUS)
    override suspend fun trips(api: BusApi, from: BusPlace, to: BusPlace, date: LocalDate): BusTripsResult =
        api.readBusTrips(BusOperatorIds.GOBUS, from.id, to.id, date.toString())
    override suspend fun seats(api: BusApi, trip: BusTrip): BusSeatMapResult = api.readBusSeats(trip)
    override fun bookUrl(from: BusPlace?, to: BusPlace?, date: LocalDate?): String =
        if (from != null && to != null) BusEndpoints.gobusBookUrl(from.id, to.id) else BusEndpoints.GOBUS_SITE
}

private class LiveSuperJetProvider : BusOperatorProvider {
    override val descriptor = BusOperatorDescriptor(
        id = BusOperatorIds.SUPERJET, nameAr = "سوبر جيت", kind = BusOperatorKind.LIVE,
        siteUrl = DistribusionEndpoints.SUPERJET_BOOKING_SITE,
    )
    override suspend fun places(api: BusApi): BusPlacesResult = api.readSuperJetPlaces()
    override suspend fun trips(api: BusApi, from: BusPlace, to: BusPlace, date: LocalDate): BusTripsResult = api.readSuperJetTrips(from, to, date)
    override suspend fun seats(api: BusApi, trip: BusTrip): BusSeatMapResult =
        BusSeatMapResult.Failed(BusOperatorIds.SUPERJET, BusError.BadRequest, Instant.now(), "")
    override fun bookUrl(from: BusPlace?, to: BusPlace?, date: LocalDate?): String = DistribusionEndpoints.SUPERJET_BOOKING_SITE
}

private class LiveHighJetProvider : BusOperatorProvider {
    override val descriptor = BusOperatorDescriptor(
        id = BusOperatorIds.HIGHJET, nameAr = "هاي جيت", kind = BusOperatorKind.LIVE,
        siteUrl = BusEndpoints.HIGHJET_SITE,
    )
    override suspend fun places(api: BusApi): BusPlacesResult = api.readBusPlaces(BusOperatorIds.HIGHJET)
    override suspend fun trips(api: BusApi, from: BusPlace, to: BusPlace, date: LocalDate): BusTripsResult =
        api.readBusTrips(BusOperatorIds.HIGHJET, from.id, to.id, date.toString())
    override suspend fun seats(api: BusApi, trip: BusTrip): BusSeatMapResult =
        BusSeatMapResult.Failed(BusOperatorIds.HIGHJET, BusError.BadRequest, Instant.now(), "")
    override fun bookUrl(from: BusPlace?, to: BusPlace?, date: LocalDate?): String =
        if (from != null && to != null && date != null) BusEndpoints.highJetBookUrl(from.id, to.id, date.toString())
        else BusEndpoints.HIGHJET_SITE
}

/**
 * SuperJet / Blue Bus, live via Distribusion (see DistribusionApi.kt).
 *
 * Cities: there is no list endpoint — only a per-code resolver
 * (GET /api/locations/{code}?type=city). The seed below is the set of
 * city codes verified live (handover 2026-12-10): EGCAI = القاهرة,
 * EGALE = الإسكندرية, EGHRG = الغردقة. The English name of each city
 * is resolved LIVE per code on every places() call; a code the API no
 * longer resolves simply drops out of the pickers instead of showing
 * a dead entry. A new city joins this list only after its code is
 * verified live — the list is a seed, not a claim of full coverage.
 * Trips are searched city-level; the exact departure/arrival stations
 * come from the connections answer's included[] records and show on
 * each trip card.
 */
private class LiveDistribusionProvider(
    private val operatorId: String,
    private val nameAr: String,
) : BusOperatorProvider {
    override val descriptor = BusOperatorDescriptor(
        id = operatorId, nameAr = nameAr, kind = BusOperatorKind.LIVE,
        siteUrl = DistribusionEndpoints.bookingSite(operatorId),
    )

    override suspend fun places(api: BusApi): BusPlacesResult {
        val readAt = Instant.now()
        val places = ArrayList<BusPlace>()
        for ((code, arabic) in KNOWN_CITIES) {
            val resolved = api.distribusion.readCity(code) ?: continue
            places += BusPlace(
                id = resolved.first, name = arabic, region = null, operator = operatorId,
                sells = true, sellsFrom = true, sellsTo = true,
                nameEn = resolved.second, cityCode = code,
            )
        }
        if (places.isEmpty()) {
            return BusPlacesResult.Failed(operatorId, BusError.UpstreamUnreachable, readAt, DistribusionEndpoints.BASE)
        }
        return BusPlacesResult.Ok(operatorId, places, emptyList(), readAt, DistribusionEndpoints.BASE)
    }

    override suspend fun trips(api: BusApi, from: BusPlace, to: BusPlace, date: LocalDate): BusTripsResult =
        api.distribusion.readTrips(operatorId, from.id, to.id, date.toString())

    override suspend fun seats(api: BusApi, trip: BusTrip): BusSeatMapResult =
        // No per-seat map on the public surface; seat choice lives inside checkout.
        BusSeatMapResult.Failed(operatorId, BusError.BadRequest, Instant.now(), "")

    override fun bookUrl(from: BusPlace?, to: BusPlace?, date: LocalDate?): String =
        DistribusionEndpoints.bookingSite(operatorId)

    companion object {
        val KNOWN_CITIES = listOf(
            "EGCAI" to "القاهرة",
            "EGALE" to "الإسكندرية",
            "EGHRG" to "الغردقة",
        )
    }
}

/**
 * A handoff operator: no live numbers, ever. The descriptor carries the
 * reason in plain words and the company's own booking site (or phone).
 * When a live provider for this id lands, this entry is replaced — the
 * id is the stable key, so saved routes and the Sources tab keep working.
 */
class HandoffBusOperator(override val descriptor: BusOperatorDescriptor) : BusOperatorProvider {
    override suspend fun places(api: BusApi): BusPlacesResult =
        BusPlacesResult.Failed(descriptor.id, BusError.BadRequest, Instant.now(), descriptor.siteUrl ?: "")
    override suspend fun trips(api: BusApi, from: BusPlace, to: BusPlace, date: LocalDate): BusTripsResult =
        BusTripsResult.Failed(descriptor.id, BusError.BadRequest, Instant.now(), descriptor.siteUrl ?: "", descriptor.bookingUrl ?: descriptor.siteUrl ?: "")
    override suspend fun seats(api: BusApi, trip: BusTrip): BusSeatMapResult =
        BusSeatMapResult.Failed(descriptor.id, BusError.BadRequest, Instant.now(), descriptor.siteUrl ?: "")
    override fun bookUrl(from: BusPlace?, to: BusPlace?, date: LocalDate?): String =
        descriptor.bookingUrl ?: descriptor.siteUrl ?: ""
}

object BusOperators {
    // A getter, not lazy and not a stored val (main, 24 Dec, completed 25 Dec): two of these rows carry
    // LanesChrome.tr(...), and `by lazy` only moved the freeze from class load to first use - the hand-off reasons
    // stayed in whichever language the process happened to be in when the bus screen was first opened. Same shape
    // as NotifSheet and HomeTime.
    // Memoised per language (review item 7, 25 Dec): the getter rebuilt five objects on every call, and each call
    // also ran LanesChrome.tr twice, so the list was rebuilt for every row a list drew. The language is the key
    // because two rows carry translated text - the same reason this is a getter and not `by lazy`.
    // One field, not two (main, 25 Dec): the list and the language it was built in were separate volatiles, so a
    // reader on another thread could pair the new list with the old language - the same fault this build fixed in
    // TransitRepo. A single immutable pair is written and read as one.
    @Volatile private var entry: Pair<String, List<BusOperatorProvider>>? = null

    val ALL: List<BusOperatorProvider> get() {
        val lang = eg.rafeeq.app.i18n.Strings.lang
        entry?.let { (l, list) -> if (l == lang) return list }
        return synchronized(this) {
            val hit = entry
            if (hit != null && hit.first == lang) hit.second else build().also { entry = lang to it }
        }
    }

    private fun build(): List<BusOperatorProvider> = listOf(
        LiveGoBusProvider(),
        LiveHighJetProvider(),
        LiveSuperJetProvider(),
        LiveDistribusionProvider(BusOperatorIds.BLUEBUS, "بلو باص"),
        HandoffBusOperator(
            BusOperatorDescriptor(
                id = BusOperatorIds.WHITEBUS, nameAr = "وايت باص", kind = BusOperatorKind.HANDOFF,
                siteUrl = "https://whitebusegypt.com",
                bookingUrl = "https://whitebusegypt.com",
                handoffReasonAr = LanesChrome.tr("وايت باص ملهاش واجهة برمجية عامة للحجز أو المقاعد، فالرحلات والأسعار الحية مش متاحة هنا — احجز من موقع الشركة."),
            ),
        ),
        HandoffBusOperator(
            BusOperatorDescriptor(
                id = BusOperatorIds.PUBLIC_SECTOR, nameAr = "شركات القطاع العام", kind = BusOperatorKind.HANDOFF,
                // No single booking site exists for these companies: the action is the phone, not a URL.
                siteUrl = null,
                bookingUrl = null,
                handoffReasonAr = LanesChrome.tr("شركات القطاع العام ملهاش حجز أونلاين هنا — احجز من تطبيق «سهل» أو اتصل بالخط الساخن."),
                dialNumber = "5900",
            ),
        ),
    )

    fun byId(id: String): BusOperatorProvider? = ALL.firstOrNull { it.descriptor.id == id }
    fun live(): List<BusOperatorProvider> = ALL.filter { it.descriptor.kind == BusOperatorKind.LIVE }
    fun handoffs(): List<BusOperatorProvider> = ALL.filter { it.descriptor.kind == BusOperatorKind.HANDOFF }
}
