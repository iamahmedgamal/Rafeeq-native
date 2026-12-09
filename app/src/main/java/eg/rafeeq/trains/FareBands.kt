package eg.rafeeq.trains

/**
 * Fare bands: station-count zones with the band shown; source names/URLs are
 * recorded for the Sources tab ONLY (Ahmed's rule). The price-date line
 * (source date + read date) IS shown under the fare card per Instinct
 * 2026-12-09 answer 4 — dates are freshness labels, not citations.
 *
 * HARD RULE: fares are NEVER hard-coded in the bundle. No fare number appears
 * anywhere in this module's code. A [FareBandSet] arrives only from one of:
 *  1. The Rafeeq dashboard's published content (Firestore — the React tree
 *     already publishes transit fares this way via `usePublishedConfig`), or
 *  2. Firebase Remote Config, if the coordinator prefers it.
 * …and is cached in Room with its source URL + checked date + version.
 *
 * When no band set is cached for a network, the fare section shows
 * "الأجرة غير متاحة حاليًا" — never a stale number, never an invented one.
 *
 * Values the dashboard should publish first (documented here AND in
 * TRAINS_PLAN.md §5 — the dashboard is the only place they live as data):
 * - Cairo metro, 9 / 16 / 23 / 39 stations → 10 / 12 / 15 / 20 EGP.
 *   Source: cairo.gov.eg metro tickets page, "تاريخ التحديث: يونيو 2026",
 *   checked 2026-12-09. Above 39 stations no ticket is published → no price.
 *   (The operator's own Line 3 page, mobilitycairo.com, publishes the same bands.)
 * - LRT: up to 3 stations 10 EGP · up to 7 stations 15 EGP · more than 7: 20 EGP
 *   (cairo.gov.eg LRT page, update 2026, read 2026-12-09).
 * - BRT (Ring Road): up to 4 stations 5 EGP · up to 9: 10 EGP · up to 14: 15 EGP
 *   (cairo.gov.eg BRT page, June 2026, read 2026-12-08). Higher bands are
 *   unconfirmed → no price shown for them.
 * - ENR train fares are NOT bands: they come per class per segment from the
 *   live booking API ([TrainClassAvailability.fareEgp]) and are never stored here.
 *
 * Ticket colours (metro): ≤9 stations yellow, ≤16 green, ≤23 red — the React
 * tree's `ticketTier()`. Labels live in the published band set, not in code.
 */

interface FareBandProvider {
    /** Cached set, or null when nothing was ever published + cached. */
    suspend fun cachedBandSet(network: String): FareBandSet?

    /** Pull the latest published sets (dashboard / Remote Config) and cache them. */
    suspend fun refreshAll()

    /** Price for a trip of [stationCount] stations, or null when no band covers it. */
    suspend fun fareFor(network: String, stationCount: Int): FareBand?
}

class RoomFareBandProvider(
    private val db: TrainsDatabase,
    private val serialiser: TrainsCacheSerialiser,
    /** The dashboard/Remote-Config fetch. Swapped by the coordinator; see below. */
    private val remote: FareBandRemoteSource,
) : FareBandProvider {

    override suspend fun cachedBandSet(network: String): FareBandSet? {
        val row = db.fareBandDao().get(network) ?: return null
        return serialiser.deserialiseFareBandSet(row.payloadJson)
    }

    override suspend fun refreshAll() {
        val sets = remote.fetchPublishedSets() // cheap: one small document, not per-route
        for (set in sets) {
            db.fareBandDao().put(
                CachedFareBandSet(
                    network = set.network,
                    payloadJson = serialiser.serialiseFareBandSet(set),
                    version = set.version,
                    sourceUrl = set.source.url,
                    sourceReadAtEpochMs = set.source.readAt.toEpochMilli(),
                    datasetCheckedAt = set.source.datasetCheckedAt,
                ),
            )
        }
    }

    override suspend fun fareFor(network: String, stationCount: Int): FareBand? {
        val set = cachedBandSet(network) ?: return null
        return set.bands.firstOrNull { stationCount <= it.maxStations }
    }
}

/**
 * Remote source seam. Implement against whichever the native app already uses:
 * Firestore document `publishedContent/cairoBusTariff`-style (the React tree's
 * `usePublishedConfig('cairoBusTariff', …)` pattern — dashboard-published, with
 * per-row source + date), or Remote Config. The interface returns whole sets so
 * the dashboard stays the single place fares are edited — the app never edits
 * fares itself.
 */
interface FareBandRemoteSource {
    suspend fun fetchPublishedSets(): List<FareBandSet>
}

