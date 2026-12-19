package eg.rafeeq.app.transit.bus

import android.content.Context
import eg.rafeeq.app.transit.MiniJson

/**
 * The two published tables the «محافظة ← مدينة» picker reads, loaded once per process from the app's assets.
 *
 * Both are data with a source per row, not settings: `cityGovernorates.json` (city → governorate, one OSM object
 * and read day per row) and `highjetStops.json` (High Jet's own Arabic stop names and the governorate its branches
 * page groups them under). Nothing is derived here — parsing and the grouping rules live in
 * [cityGovernorateTable], [highJetStopTable] and [buildGovernorateIndex], which are pure and unit-tested.
 */
object GovernoratePickData {

    const val CITY_ASSET = "data/cityGovernorates.json"
    const val HIGHJET_ASSET = "data/highjetStops.json"

    data class Tables(
        val cityTable: Map<String, CityGovernorate>,
        val highJetStops: Map<String, HighJetStop>,
    ) {
        val isEmpty: Boolean get() = cityTable.isEmpty() && highJetStops.isEmpty()
    }

    @Volatile
    private var cached: Tables? = null

    fun load(context: Context): Tables {
        cached?.let { return it }
        val tables = Tables(
            cityTable = cityGovernorateTable(read(context, CITY_ASSET)),
            highJetStops = highJetStopTable(read(context, HIGHJET_ASSET)),
        )
        cached = tables
        return tables
    }

    /** A missing or broken asset degrades to an empty table: the picker then shows one unlinked section, not a crash. */
    private fun read(context: Context, asset: String): Map<String, Any?>? = runCatching {
        val text = context.applicationContext.assets.open(asset).bufferedReader(Charsets.UTF_8).use { it.readText() }
        MiniJson.parse(text) as? Map<String, Any?>
    }.getOrNull()
}
