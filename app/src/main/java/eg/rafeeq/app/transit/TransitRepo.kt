package eg.rafeeq.app.transit

import android.content.Context
import eg.rafeeq.app.R

/** Bundled transit reference data (exported from legacy src/data/transit.js and the ENR/superjet/nile-bus data files). */
class TransitRepo(val root: JMap, val extra: JMap) {
    val data = TransitData(root)
    private fun list(k: String): List<JMap> = T.jmaps(root[k])
    private fun obj(k: String): JMap = T.jmap(root[k])
    val metroStations get() = list("METRO_STATIONS")
    /** The lines as the source orders them: id, name, colour and the stations in running order. */
    val metroLines get() = obj("METRO_LINES")
    val trainStations get() = list("TRAIN_STATIONS")
    val trainClasses get() = list("TRAIN_CLASSES")
    val trains: List<JMap> by lazy { TransitModel.cleanTrains(list("TRAINS")) }
    val microbusHubs get() = list("MICROBUS_HUBS")
    /**
     * Giza yards/squares from legacy GIZA_YARDS (giza.gov.eg, checked
     * 2026-12-08). The bundled transit_data.json does not export this key
     * yet, so this is empty until the data re-export lands; the UI renders
     * the section only when rows exist. Safe accessor: a missing key must
     * never crash the stands tab.
     */
    val gizaYards: List<JMap> get() = T.jmaps(root["GIZA_YARDS"])
    val publicBuses get() = list("PUBLIC_BUSES")
    val intercity get() = list("INTERCITY_BUSES")
    val subscriptions get() = list("METRO_SUBSCRIPTIONS")
    val brt get() = obj("BRT_ROUTE")
    val sources get() = obj("TRANSIT_SOURCES")
    val lrtNetworks get() = data.lrtAndMonorail
    val railStations: List<String> by lazy { TransitModel.railStations(trains) }
    val enr: EnrSample by lazy { EnrSample(T.jrows(extra["ENR_SAMPLE_FARES"]), T.jmap(extra["ENR_TIME_CONFLICTS_1124"]), T.jmap(extra["ENR_CONFLICT_DATES"])) }

    companion object {
        // Keyed by the installed pack's version and hash, the way ServiceCatalog does it (build review, 25 Dec):
        // the cache was a bare field, so a dashboard publish that landed while the app was running was never read -
        // the process kept answering from the data it parsed at first open. [invalidate] is the explicit door for a
        // caller that installs a pack and wants it live immediately.
        // One field, not two (review item 8, 25 Dec): the key and the repo it belongs to were separate volatiles, so
        // a reader on another thread could pair the new repo with the old key between the two writes and be told the
        // cache was stale - or worse, be handed a repo built for a pack that is no longer installed. A single
        // immutable pair is written and read as one.
        @Volatile private var entry: Pair<String, TransitRepo>? = null

        /** Drops the process cache; the next [load] reads whatever pack is installed now. */
        fun invalidate() {
            synchronized(this) { entry = null }
        }

        fun load(context: Context): TransitRepo {
            val key = eg.rafeeq.app.datapacks.DataPacks.installedVersion(context, "transitData").toString() +
                ":" + eg.rafeeq.app.datapacks.DataPacks.installedHash(context, "transitData")
            entry?.let { (k, repo) -> if (k == key) return repo }
            return synchronized(this) {
                val hit = entry
                if (hit != null && hit.first == key) hit.second else {
                    fun read(id: Int) = context.resources.openRawResource(id).bufferedReader(Charsets.UTF_8).use { it.readText() }
                    // A dashboard publish first (hash-versioned document), res/raw as the floor — the same order
                    // ServiceCatalog reads in. Until the pack was named in DOCUMENT_PACK_IDS the publish was installed
                    // and never read (main, 19 Dec).
                    val installed = eg.rafeeq.app.datapacks.DataPacks.readInstalledText(context, "transitData")
                    // Merge, never replace (main, 19 Dec): a pack published before a key existed used to wipe
                    // that key out of the running app. Shot 45-lrt-tab on 56476504 lost LRT_AND_MONORAIL this
                    // way and the LRT calculator came up with no line chips and no route.
                    val transitText = eg.rafeeq.app.datapacks.DataPacks.mergeInstalledText(
                        read(R.raw.transit_data), installed, "transitData",
                    )
                    TransitRepo(T.jmap(MiniJson.parse(transitText)), T.jmap(MiniJson.parse(read(R.raw.transit_extra))))
                        .also { entry = key to it }
                }
            }
        }
    }
}

