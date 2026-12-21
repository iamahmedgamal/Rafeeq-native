package eg.rafeeq.trains

import eg.rafeeq.app.transit.TransportPriceSource
import eg.rafeeq.app.transit.bus.BusRepository
import eg.rafeeq.app.transit.bus.BusSourcesProvider
import java.time.Instant

/**
 * The Sources tab contract (Ahmed's rule, 2026-12-09 19:40 EET).
 *
 * ALL sources live ONLY in Profile > «مصادر المعلومات». No trains/transit screen
 * renders a source line, a source date, or an "آخر قراءة / آخر تحديث" line.
 * The trains module therefore does two things:
 *  1. It records provenance on every value it reads ([SourceAttribution], kept in
 *     the data layer and in Room — never rendered on trains screens).
 *  2. It exposes [TrainsSourcesProvider], which the Profile Sources tab calls to
 *     collect the entries below. The Profile tab owns the rendering; this module
 *     only supplies the facts.
 *
 * What goes in the Sources tab for trains (one entry per distinct source):
 *  - ENR booking search (seats + fares): URL, last read time, route + date it was read for.
 *  - ENR day timetable (stop times): URL, last read time, date window.
 *  - ENR station list: URL, last read time.
 *  - Fare bands (metro / LRT / BRT): dashboard source URL + checked date + version.
 *  - Intercity buses: live reads direct from GoBus, HighJet, SuperJet and
 *    BlueBus (see [BusSourcesProvider]), plus honest handoff entries for
 *    White Bus and the public-sector companies. No relay anywhere — the
 *    relay existed only because the WebView needed CORS; native reads the
 *    operators directly. (The stale relay stub in EnrApi.IntercityBusRelay
 *    is still present as uncalled code until a real checkout removes it.)
 *  - Station coordinates used for "nearest station" + tracking: origin note
 *    (React nearest-station list; 18 of 39 ENR stations — the other 21 unverified).
 *  - Crowd reports: labelled as user reports, never as an official source.
 *
 * The "الحجز الرسمي" button on trains screens is NOT a source line: it is the
 * action that buys the ticket. Its full attribution entry still lives here.
 * (Interpretation note for the coordinator — if Ahmed wants even that button
 * moved, it is one call-site in TrainsScreens.kt.)
 */

/** One row in Profile > مصادر المعلومات. */
data class SourceEntry(
    val titleAr: String,        // e.g. "قطارات السكة الحديد — المقاعد والأسعار"
    val detailAr: String,       // e.g. "القاهرة ← الإسكندرية · يوم 09/12/2026"
    val url: String?,
    val readAt: Instant?,       // last read; null when never read yet
    val datasetCheckedAt: String? = null,
    /** True when the value comes from users, not an official source. Rendered with a distinct badge. */
    val isUserReport: Boolean = false,
)

interface TrainsSourcesProvider {
    /** Current entries for the Sources tab. Cheap to call; reads Room + in-memory state. */
    suspend fun collectSourceEntries(): List<SourceEntry>
}

/** Default implementation: builds entries from the repository's last-known reads + fare bands. */
class DefaultTrainsSourcesProvider(
    private val repository: TrainsRepository,
    private val fareBands: FareBandProvider,
    /** Live bus repository (BusWiring); null keeps the provider trains-only. */
    private val busRepository: BusRepository? = null,
    /** Bundled snapshot reader for the bus snapshot-meta entry; null skips it. */
    private val priceSource: TransportPriceSource? = null,
) : TrainsSourcesProvider {
    override suspend fun collectSourceEntries(): List<SourceEntry> {
        val entries = mutableListOf<SourceEntry>()
        repository.lastDayBoardRead()?.let { read ->
            entries += SourceEntry(
                titleAr = "قطارات السكة الحديد — المقاعد والأسعار",
                detailAr = "${read.from.displayAr()} ← ${read.to.displayAr()} · يوم ${read.date}",
                url = EnrEndpoints.bookingLink(read.from, read.to, read.date),
                readAt = read.readAt,
            )
            read.timetableReadAt?.let { tt ->
                entries += SourceEntry(
                    titleAr = "قطارات السكة الحديد — جدول اليوم ومواعيد المحطات",
                    detailAr = "يوم ${read.date}",
                    url = EnrEndpoints.TIMETABLE,
                    readAt = tt,
                )
            }
        }
        repository.lastStationListRead()?.let { readAt ->
            entries += SourceEntry(
                titleAr = "قطارات السكة الحديد — قائمة المحطات",
                detailAr = "39 محطة تعرفها بوابة الحجز الرسمية",
                url = EnrEndpoints.STATIONS,
                readAt = readAt,
            )
        }
        for (network in listOf("metro", "lrt", "brt")) {
            fareBands.cachedBandSet(network)?.let { set ->
                entries += SourceEntry(
                    titleAr = "تعريفة ${fareNetworkAr(network)} — شرائح عدد المحطات",
                    detailAr = "إصدار ${set.version}",
                    url = set.source.url,
                    readAt = set.source.readAt,
                    datasetCheckedAt = set.source.datasetCheckedAt,
                )
            }
        }
        // Intercity buses — live entries from the bus module (direct reads,
        // no relay). Absent only when no bus repository was wired in.
        busRepository?.let { bus ->
            entries += BusSourcesProvider(bus, priceSource).collectSourceEntries()
        }
        // Counted from the catalogue itself, never typed: the station list and its coordinate flags
        // are the one source, so a station that gains or loses a verified pin moves this line with it.
        val stationsTotal = EnrStations.ALL.size
        val stationsWithCoordinates = EnrStations.ALL.count { it.hasVerifiedCoordinates }
        entries += SourceEntry(
            titleAr = "إحداثيات محطات القطارات",
            detailAr = "$stationsWithCoordinates من $stationsTotal محطة بإحداثيات مؤكدة من قائمة المحطات الكبرى؛ الباقي بلا إحداثيات مؤكدة بعد",
            url = null,
            readAt = null,
        )
        return entries
    }

    private fun fareNetworkAr(network: String): String = when (network) {
        "metro" -> "المترو"
        "lrt" -> "قطار العاصمة"
        "brt" -> "الأتوبيس الترددي"
        else -> network
    }
}
