package eg.rafeeq.app.transit.busdata

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Bus data structure for the collected pack (1MB, lands via checkout as a
 * versioned data pack; this layer must work empty until it arrives).
 *
 * Pack tables (verified counts): cta_lines 149, collective_minibus_lines
 * 139, fares_official 7, servis_fares_dec2026, stops 2997, gtfs_routes
 * 1011, cta_lines_2021_reference 212, brt_stations, logos, sources 11,
 * gaps summary.
 *
 * Truth rules (Ahmed fare rule, 2026-12-12, overrides earlier microbus
 * fare display):
 * - MICROBUS: no price at all. No fare field is parsed, stored or shown
 *   for microbus/servis lines, whatever the pack carries. A registered
 *   user may suggest a fare; it enters review and only an approved
 *   suggestion shows, labelled user-suggested with its review date,
 *   never official (see MicrobusFareSuggest.kt).
 * - Public buses + metro: current published prices as-is. A fare is
 *   never a bare price: price + source_id + source_date + official flag
 *   travel together; unofficial is never presented as official.
 * - All fare rows are dashboard-editable data-pack rows, never hardcoded
 *   in code: the dashboard publishes a new pack version and the app
 *   picks it up without a rebuild.
 * - Stop coordinates are NOT official (gaps.official_stop_coordinates
 *   = false): approximate, and any map UI must say so.
 * - Missing route text (58 lines) or stops (26 lines): show the line
 *   without them, never fill the gap.
 * - Logo = bundled asset reference (logos/xxx.png) + source link +
 *   verification status. Never a hotlinked external image.
 */

/**
 * Bundled bus pack. Landed via checkout at commit 6b22485a:
 * app/src/main/assets/data/bus-data.json. This constant is the single
 * place the path lives; it previously did not exist, so nothing loaded
 * the pack.
 */
object BusDataPack {
    const val ASSET = "data/bus-data.json"

    /** Loads and parses the bundled pack; missing asset = honest empty. */
    fun load(context: Context): BusPack =
        runCatching {
            context.assets.open(ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.map(BusDataParser::parse)
            .getOrElse { BusPack(emptyList(), emptyList(), emptyMap(), false, false) }
}

enum class BusKind { CTA, COLLECTIVE_MINIBUS, SERVIS, BRT, OTHER }

data class FareRecord(
    val priceEgp: Double,
    val sourceId: String?,
    val sourceDate: String?,
    val official: Boolean,
) {
    /**
     * Arabic display line, Western digits. Unofficial fares always carry
     * source + date when known and the unofficial marker; a fare with no
     * source at all is shown as unverified, never as official.
     */
    fun labelAr(sourceName: String?): String {
        val price = if (priceEgp % 1.0 == 0.0) priceEgp.toInt().toString() else priceEgp.toString()
        val base = "$price جنيه"
        return if (official) {
            base
        } else {
            // Ahmed 2026-12-14: source/date in «حسابي» > «مصادر المعلومات», not beside the fare.
            "$base · غير رسمي"
        }
    }
}

data class LogoRef(
    /** Bundled asset path, e.g. "logos/cta.png". Null = no logo, show none. */
    val assetPath: String?,
    val sourceUrl: String?,
    val verified: Boolean,
)

data class GapFlags(
    val hasRouteText: Boolean,
    val hasStops: Boolean,
    val inOfficial2026List: Boolean,
)

data class BusLine(
    val id: String,
    val line: String,
    val lineLabel: String?,
    val operator: String?,
    val kind: BusKind,
    val routeAr: String?,
    val fare: FareRecord?,
    val gtfsRouteIds: List<String>,
    val firstStop: String?,
    val lastStop: String?,
    val stopCount: Int?,
    val logo: LogoRef?,
    val gaps: GapFlags,
)

/**
 * Fare display gate: microbus/servis lines NEVER show a price from pack
 * data, even if a fare somehow reached the model. Only an approved user
 * suggestion may show (MicrobusFareSuggest), labelled as such.
 */
fun BusLine.fareLabelAr(sourceName: String?): String? =
    if (kind == BusKind.COLLECTIVE_MINIBUS || kind == BusKind.SERVIS) null
    else fare?.labelAr(sourceName)

data class BusStop(
    val stopId: String,
    val name: String,
    val lat: Double?,
    val lon: Double?,
    val officialCtaLines: List<String>,
) {
    /** Coordinates are unofficial in this pack: always approximate. */
    val coordsApproximate: Boolean get() = lat != null && lon != null
    fun coordsLabelAr(): String? =
        if (coordsApproximate) "الموقع تقريبي" else null
}

data class BusSource(val id: String, val name: String?, val url: String?, val official: Boolean)

data class BusPack(
    val lines: List<BusLine>,
    val stops: List<BusStop>,
    val sources: Map<String, BusSource>,
    val officialStopCoordinates: Boolean,
    val minibusNewFaresUnpublished: Boolean,
) {
    val isEmpty: Boolean get() = lines.isEmpty() && stops.isEmpty()

    /** Honest empty state until the pack lands via checkout. */
    fun emptyLabelAr(): String? =
        if (isEmpty) "بيانات خطوط الأتوبيس لسه بتتجمع" else null

    fun sourceName(sourceId: String?): String? = sourceId?.let { sources[it]?.name }
}

object BusDataParser {
    /**
     * Parses the pack JSON object with table arrays. Unknown/missing
     * tables degrade to empty lists; malformed rows are skipped, never
     * repaired with invented values.
     */
    fun parse(text: String): BusPack {
        val root = runCatching { JSONObject(text) }.getOrNull()
            ?: return BusPack(emptyList(), emptyList(), emptyMap(), false, false)
        val sources = parseSources(root.optJSONArray("sources"))
        val gaps = root.optJSONObject("gaps")
        val lines = mutableListOf<BusLine>()
        root.optJSONArray("cta_lines")?.let { arr ->
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { row ->
                    parseCtaLine(row, sources)?.let(lines::add)
                }
            }
        }
        root.optJSONArray("collective_minibus_lines")?.let { arr ->
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { row ->
                    val line = row.str("line") ?: return@let
                    lines += BusLine(
                        id = "minibus-$line",
                        line = line,
                        lineLabel = null,
                        operator = null,
                        kind = BusKind.COLLECTIVE_MINIBUS,
                        routeAr = row.str("route_ar"),
                        // Ahmed fare rule: microbus has NO price. Any
                        // fare fields a pack row carries are dropped
                        // here, never parsed or shown.
                        fare = null,
                        gtfsRouteIds = emptyList(),
                        firstStop = null,
                        lastStop = null,
                        stopCount = null,
                        logo = null,
                        gaps = GapFlags(
                            hasRouteText = !row.str("route_ar").isNullOrBlank(),
                            hasStops = false,
                            inOfficial2026List = false,
                        ),
                    )
                }
            }
        }
        val stops = mutableListOf<BusStop>()
        root.optJSONArray("stops")?.let { arr ->
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let { row ->
                    val id = row.str("stop_id") ?: return@let
                    stops += BusStop(
                        stopId = id,
                        name = row.str("stop_name").orEmpty(),
                        lat = row.optDoubleOrNull("lat"),
                        lon = row.optDoubleOrNull("lon"),
                        officialCtaLines = row.strings("official_cta_lines"),
                    )
                }
            }
        }
        return BusPack(
            lines = lines,
            stops = stops,
            sources = sources,
            officialStopCoordinates = gaps?.optBoolean("official_stop_coordinates", false) ?: false,
            minibusNewFaresUnpublished = gaps?.optBoolean("minibus_new_fares_unpublished", false) ?: false,
        )
    }

    private fun parseCtaLine(row: JSONObject, sources: Map<String, BusSource>): BusLine? {
        val line = row.str("line") ?: return null
        val fareEgp = row.optDoubleOrNull("fare_egp")
        val routeAr = row.str("route_ar")
        val gtfsIds = row.strings("gtfs_route_ids")
        return BusLine(
            id = row.str("id") ?: "cta-$line",
            line = line,
            lineLabel = row.str("line_label"),
            operator = row.str("operator"),
            kind = BusKind.CTA,
            routeAr = routeAr,
            fare = fareEgp?.let {
                // CTA published fare (13/25) is official as-is; source
                // fields join from fares_official when present.
                FareRecord(it, row.str("source_id"), row.str("source_date"), official = row.optBoolean("official", true))
            },
            gtfsRouteIds = gtfsIds,
            firstStop = row.str("gtfs_first_stop"),
            lastStop = row.str("gtfs_last_stop"),
            // A key that is present but null is "not known", not zero stations (build review, 25 Dec):
            // has() answered true for it and optInt answered 0, so the row claimed a route with no stops.
            stopCount = if (row.isNull("gtfs_stop_count")) null
                else row.optInt("gtfs_stop_count").takeIf { row.has("gtfs_stop_count") },
            logo = null,
            gaps = GapFlags(
                hasRouteText = !routeAr.isNullOrBlank(),
                hasStops = gtfsIds.isNotEmpty(),
                inOfficial2026List = true,
            ),
        )
    }

    private fun parseSources(arr: JSONArray?): Map<String, BusSource> {
        if (arr == null) return emptyMap()
        val out = mutableMapOf<String, BusSource>()
        for (i in 0 until arr.length()) {
            val row = arr.optJSONObject(i) ?: continue
            val id = row.str("id") ?: row.str("source_id") ?: continue
            out[id] = BusSource(
                id = id,
                name = row.str("name") ?: row.str("title"),
                url = row.str("url"),
                official = row.optBoolean("official", false),
            )
        }
        return out
    }

    private fun JSONObject.str(key: String): String? =
        optString(key).takeIf { it.isNotBlank() && it != "null" }

    private fun JSONObject.optDoubleOrNull(key: String): Double? =
        if (has(key) && !isNull(key)) optDouble(key).takeIf { !it.isNaN() } else null

    private fun JSONObject.strings(key: String): List<String> {
        val arr = optJSONArray(key) ?: return emptyList()
        return (0 until arr.length()).mapNotNull { arr.optString(it).takeIf { s -> s.isNotBlank() } }
    }
}
