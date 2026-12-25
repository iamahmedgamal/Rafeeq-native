package eg.rafeeq.app.transit.bus

import eg.rafeeq.app.transit.TransportPriceSource
import java.time.Instant
import java.time.LocalDate

/**
 * Bus repository — the single seam the ViewModel talks to. It never
 * talks to [BusApi] / [DistribusionApi] directly, so a source can be
 * swapped without touching UI.
 *
 * Freshness rules (same as trains, applied to buses):
 * - Seat/fare reads are NEVER cached as fresh: every board() call is a
 *   new network read at the moment the user asks. There is NO Room
 *   cache and NO in-memory board cache here — a count nobody just read
 *   is a count that is already old.
 * - The ONLY fallback is the bundled snapshot ([BusFallback]), shown
 *   WITH its sample day + read day and availability "uncertain" — never
 *   silently as fresh, never as a seat count.
 * - A 401/403 from Distribusion ([BusError.Gated]) falls back to the
 *   operator's HANDOFF card, per the handover — not to the snapshot,
 *   not to an empty board.
 * - An operator that answers OK with zero trips is an EMPTY live
 *   board, not an error and not "sold out": BlueBus Cairo→Alexandria
 *   genuinely runs no service (verified live 2026-12-10), and the
 *   screen must say exactly that.
 * - Provenance: every live read + every snapshot use is recorded in
 *   [lastReads] (in-memory, process lifetime) for Profile >
 *   «مصادر المعلومات» ([BusSources]). Nothing in this file renders a
 *   source line — the screens never show one (Ahmed's rule).
 */

/** One provenance record for the Sources tab. */
data class BusSourceRecord(
    val titleAr: String,
    val detailAr: String,
    val url: String?,
    val readAt: Instant?,
    val datasetCheckedAt: String? = null,
)

sealed interface BusBoardState {
    data object Idle : BusBoardState
    data object Loading : BusBoardState
    /** The operator answered. An empty list means "no trips that day" — genuinely no service, not an error. */
    data class Live(
        val trips: List<BusTrip>,
        val operator: String,
        val readAt: Instant,
        val bookUrl: String,
        val partial: Boolean = false,
    ) : BusBoardState
    /** Live failed, but the bundled snapshot has rows for this route. Availability is uncertain by construction. */
    data class Snapshot(
        val trips: List<BusTrip>,
        val operator: String,
        val travelDate: String,
        val fetchedAt: String,
        val bookUrl: String,
    ) : BusBoardState
    /** Handoff operator, or a Distribusion operator whose endpoint was gated (401/403). */
    data class Handoff(
        val descriptor: BusOperatorDescriptor,
        val reasonAr: String,
    ) : BusBoardState
    /** Live failed AND no snapshot rows exist for this route. The booking link stays on screen so the user can act. */
    data class Unavailable(
        val operator: String,
        val reasonAr: String,
        val bookUrl: String,
    ) : BusBoardState
}

interface BusRepository {
    suspend fun places(operatorId: String): BusPlacesResult
    suspend fun board(operatorId: String, from: BusPlace, to: BusPlace, date: LocalDate): BusBoardState
    /** One trip's seat map (GoBus only). Called on tap only, never on open and never on a timer. */
    suspend fun seatMap(trip: BusTrip): BusSeatMapResult
    /** Provenance for the Sources tab (in-memory; cheap to call). */
    fun lastReads(): List<BusSourceRecord>
}

class DefaultBusRepository(
    private val api: BusApi = BusApi(),
    private val priceSource: TransportPriceSource? = null,
) : BusRepository {

    private val reads = ArrayList<BusSourceRecord>()
    private val lock = Any()

    private fun record(record: BusSourceRecord) {
        synchronized(lock) {
            reads += record
            if (reads.size > 40) reads.removeAt(0)
        }
    }

    override fun lastReads(): List<BusSourceRecord> = synchronized(lock) { reads.toList() }

    override suspend fun places(operatorId: String): BusPlacesResult {
        val provider = BusOperators.byId(operatorId)
            ?: return BusPlacesResult.Failed(operatorId, BusError.BadRequest, Instant.now(), "")
        val result = provider.places(api)
        if (result is BusPlacesResult.Ok) {
            record(
                BusSourceRecord(
                    titleAr = "أتوبيسات بين المدن — ${provider.descriptor.nameAr} (قائمة المحطات)",
                    detailAr = "${result.places.size} محطة من موقع الشركة",
                    url = result.sourceUrl,
                    readAt = result.readAt,
                ),
            )
        }
        return result
    }

    override suspend fun board(operatorId: String, from: BusPlace, to: BusPlace, date: LocalDate): BusBoardState {
        val provider = BusOperators.byId(operatorId)
            ?: return BusBoardState.Unavailable(operatorId, "شركة غير معروفة.", "")
        if (provider.descriptor.kind == BusOperatorKind.HANDOFF) {
            return BusBoardState.Handoff(provider.descriptor, provider.descriptor.handoffReasonAr ?: "")
        }
        if (from.id == to.id) {
            return BusBoardState.Unavailable(operatorId, "نقطة القيام والوصول واحدة.", provider.bookUrl(from, to, date))
        }
        return when (val result = provider.trips(api, from, to, date)) {
            is BusTripsResult.Ok -> {
                record(
                    BusSourceRecord(
                        titleAr = "أتوبيسات بين المدن — ${provider.descriptor.nameAr} (رحلات حية)",
                        detailAr = "${from.name} ← ${to.name} · يوم $date",
                        url = result.sourceUrl,
                        readAt = result.readAt,
                    ),
                )
                BusBoardState.Live(result.trips, operatorId, result.readAt, result.bookUrl)
            }
            is BusTripsResult.Failed -> when (result.error) {
                // Distribusion gated the public endpoint: back to the handoff card, never to a number.
                BusError.Gated -> BusBoardState.Handoff(
                    provider.descriptor,
                    "الواجهة العامة للشركة اتقفلت أو اتغيرت، فالمقاعد والأسعار الحية مش متاحة هنا دلوقتي — احجز من موقع الشركة.",
                )
                else -> {
                    val snapshot = priceSource?.let { BusFallback.snapshotTrips(it, operatorId, from.name, to.name) }
                    if (snapshot != null) {
                        record(
                            BusSourceRecord(
                                titleAr = "أتوبيسات بين المدن — ${provider.descriptor.nameAr} (أسعار محفوظة)",
                                detailAr = "أسعار محفوظة ليوم ${snapshot.travelDate} — مش رحلات حية ولا مقاعد",
                                url = null,
                                readAt = null,
                                datasetCheckedAt = snapshot.fetchedAt,
                            ),
                        )
                        BusBoardState.Snapshot(snapshot.trips, operatorId, snapshot.travelDate, snapshot.fetchedAt, result.bookUrl)
                    } else {
                        BusBoardState.Unavailable(
                            operatorId,
                            "الموقع ما ردّش. جرّب تاني، أو احجز من موقع الشركة.",
                            result.bookUrl,
                        )
                    }
                }
            }
        }
    }

    override suspend fun seatMap(trip: BusTrip): BusSeatMapResult {
        if (trip.operator != BusOperatorIds.GOBUS || trip.tripDataId == null || trip.tripSubDataId == null) {
            return BusSeatMapResult.Failed(trip.operator, BusError.BadRequest, Instant.now(), "")
        }
        val result = api.readBusSeats(trip)
        if (result is BusSeatMapResult.Ok) {
            record(
                BusSourceRecord(
                    titleAr = "أتوبيسات بين المدن — جو باص (خريطة مقاعد)",
                    detailAr = "رحلة ${trip.fromName} ← ${trip.toName} · قيام ${trip.departHhMm() ?: ""}",
                    url = result.sourceUrl,
                    readAt = result.readAt,
                ),
            )
        }
        return result
    }
}
