package eg.rafeeq.app.transit

import android.content.Context
import eg.rafeeq.app.R

/** Bundled transit reference data (exported from legacy src/data/transit.js and the ENR/superjet/nile-bus data files). */
class TransitRepo(val root: JMap, val extra: JMap) {
    val data = TransitData(root)
    @Suppress("UNCHECKED_CAST") private fun list(k: String) = root[k] as List<JMap>
    @Suppress("UNCHECKED_CAST") private fun obj(k: String) = root[k] as JMap
    val metroStations get() = list("METRO_STATIONS")
    val trainStations get() = list("TRAIN_STATIONS")
    val trainClasses get() = list("TRAIN_CLASSES")
    val trains: List<JMap> by lazy { TransitModel.cleanTrains(list("TRAINS")) }
    val microbusHubs get() = list("MICROBUS_HUBS")
    val publicBuses get() = list("PUBLIC_BUSES")
    val intercity get() = list("INTERCITY_BUSES")
    val subscriptions get() = list("METRO_SUBSCRIPTIONS")
    val brt get() = obj("BRT_ROUTE")
    val sources get() = obj("TRANSIT_SOURCES")
    val lrtNetworks get() = data.lrtAndMonorail
    val railStations: List<String> by lazy { TransitModel.railStations(trains) }
    @Suppress("UNCHECKED_CAST") val enr: EnrSample by lazy { EnrSample(extra["ENR_SAMPLE_FARES"] as List<List<Any?>>, extra["ENR_TIME_CONFLICTS_1124"] as JMap, extra["ENR_CONFLICT_DATES"] as JMap) }

    companion object {
        @Volatile private var cached: TransitRepo? = null
        fun load(context: Context): TransitRepo = cached ?: synchronized(this) {
            cached ?: run {
                fun read(id: Int) = context.resources.openRawResource(id).bufferedReader(Charsets.UTF_8).use { it.readText() }
                @Suppress("UNCHECKED_CAST") TransitRepo(MiniJson.parse(read(R.raw.transit_data)) as JMap, MiniJson.parse(read(R.raw.transit_extra)) as JMap).also { cached = it }
            }
        }
    }
}
