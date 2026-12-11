package eg.rafeeq.app.transit.trainfares

import org.json.JSONArray
import org.json.JSONObject

/**
 * ENR (سكك حديد مصر) verified fare table.
 *
 * Verified pack (Instinct, 2026-12-12): 1,845 prices over 869 station
 * pairs, 28 pricing files carrying prices, station_join 649 matches
 * (620 high confidence, 29 medium). Data date 2026-12-10. Source rule
 * stated in the data file itself: only prices present in the source
 * table, nothing computed from coefficients.
 *
 * Gaps from the data file, respected here, never filled:
 * - 619 of 741 stations have no price at all.
 * - 630 of 812 trains have no price for their own route.
 * - 17 of 46 pricing files carry no prices.
 * - Live seats and delays are NOT in this source (live seats come from
 *   the ENR live-seats client; never read them from here).
 * - 92 stations are not in ENR; 376 stop rows carry a corrupted Arabic
 *   note (rows are skipped if malformed, never repaired).
 *
 * Rules:
 * - No row, no price. Lookup returns null; UI shows no fare, not zero.
 * - Every displayed price carries the data date beside it.
 * - Pair lookup is symmetric ONLY through an existing row: a row stored
 *   B->A answers A->B (pair pricing), flagged [TrainFareLookup.reversed]
 *   so the UI/manifest can audit it. No row in either direction = null.
 *   FLAGGED for Instinct confirmation at push time.
 * - Station-name lookup is exact after normalisation; a medium-confidence
 *   station_join match is flagged, never silently treated as high.
 * - Dashboard-editable data pack, never hardcoded prices.
 */
object TrainFaresPack {
    /**
     * Bundled asset path. FLAGGED: landing filename not yet confirmed by
     * the pusher (bus pack landed as data/bus-data.json); this is the
     * single place to change when the fare pack lands via checkout.
     */
    const val ASSET = "data/train-fares.json"

    /** Verified data date; pack may override via its own date field. */
    const val DATA_DATE = "2026-12-10"
}

data class TrainFareRow(
    val pricingFileCode: String?,
    val pricingFile: String?,
    val stationACode: String,
    val stationA: String?,
    val stationBCode: String,
    val stationB: String?,
    val distanceKm: Double?,
    val priceEgp: Double,
)

data class StationJoin(
    val stationCode: String,
    val stationName: String?,
    /** "high" or "medium" per station_join; anything else = unknown. */
    val confidence: String?,
)

data class TrainFareLookup(
    val row: TrainFareRow,
    /** True when the stored row runs opposite to the asked direction. */
    val reversed: Boolean,
    /** True when either station matched via a medium-confidence join. */
    val mediumConfidenceJoin: Boolean,
    val dataDate: String,
) {
    val priceEgp: Double get() = row.priceEgp

    /** Arabic label, Western digits, data date always beside the price. */
    fun labelAr(): String {
        val price = if (priceEgp % 1.0 == 0.0) priceEgp.toInt().toString() else priceEgp.toString()
        return "$price جنيه · بيانات $dataDate"
    }
}

class TrainFareTable(
    val rows: List<TrainFareRow>,
    val joins: List<StationJoin> = emptyList(),
    val dataDate: String = TrainFaresPack.DATA_DATE,
) {
    val isEmpty: Boolean get() = rows.isEmpty()

    private val byPair: Map<Pair<String, String>, TrainFareRow> =
        rows.associateBy { it.stationACode to it.stationBCode }

    private val joinByName: Map<String, StationJoin> =
        joins.mapNotNull { j -> j.stationName?.let { normalise(it) to j } }.toMap()

    private val joinByCode: Map<String, StationJoin> =
        joins.associateBy { it.stationCode }

    /**
     * Fare for a station-code pair, or null when no row exists in either
     * direction. Never computes, interpolates or falls back to a
     * neighbouring pair.
     */
    fun lookupByCodes(fromCode: String, toCode: String): TrainFareLookup? {
        byPair[fromCode to toCode]?.let {
            return TrainFareLookup(it, reversed = false, medium(fromCode, toCode), dataDate)
        }
        byPair[toCode to fromCode]?.let {
            return TrainFareLookup(it, reversed = true, medium(fromCode, toCode), dataDate)
        }
        return null
    }

    /**
     * Fare by station names via station_join (exact after normalisation)
     * or the names carried on the rows themselves. Unknown name = null.
     */
    fun lookupByNames(fromName: String, toName: String): TrainFareLookup? {
        val from = codeForName(fromName) ?: return null
        val to = codeForName(toName) ?: return null
        return lookupByCodes(from, to)
    }

    private fun codeForName(name: String): String? {
        val n = normalise(name)
        joinByName[n]?.let { return it.stationCode }
        rows.firstOrNull { it.stationA?.let(::normalise) == n }?.let { return it.stationACode }
        rows.firstOrNull { it.stationB?.let(::normalise) == n }?.let { return it.stationBCode }
        return null
    }

    private fun medium(a: String, b: String): Boolean =
        joinByCode[a]?.confidence == "medium" || joinByCode[b]?.confidence == "medium"

    companion object {
        /** Arabic-insensitive-enough normalisation for exact matching. */
        fun normalise(s: String): String = s.trim()
            .replace(Regex("[ً-ٰٟ]"), "")
            .replace('إ', 'ا').replace('أ', 'ا').replace('آ', 'ا')
            .replace('ة', 'ه').replace('ى', 'ي')
            .replace(Regex("\\s+"), " ")
    }
}

object TrainFaresParser {
    /**
     * Parses the fare pack. Accepted shapes (wrapper key FLAGGED, to pin
     * against the landed file): bare array of rows, or object carrying
     * rows under "fares"/"prices"/"data" plus optional "station_join"
     * and "data_date"/"date". Malformed rows are skipped, never repaired;
     * a row without both station codes or a positive price is dropped.
     */
    fun parse(text: String): TrainFareTable {
        val trimmed = text.trim()
        if (trimmed.startsWith("[")) {
            val arr = runCatching { JSONArray(trimmed) }.getOrNull()
                ?: return TrainFareTable(emptyList())
            return TrainFareTable(parseRows(arr))
        }
        val root = runCatching { JSONObject(trimmed) }.getOrNull()
            ?: return TrainFareTable(emptyList())
        val rowsArr = root.optJSONArray("fares")
            ?: root.optJSONArray("prices")
            ?: root.optJSONArray("data")
        val joins = parseJoins(root.optJSONArray("station_join"))
        val date = root.optString("data_date").takeIf { it.isNotBlank() }
            ?: root.optString("date").takeIf { it.isNotBlank() }
            ?: TrainFaresPack.DATA_DATE
        return TrainFareTable(
            rows = rowsArr?.let(::parseRows) ?: emptyList(),
            joins = joins,
            dataDate = date,
        )
    }

    private fun parseRows(arr: JSONArray): List<TrainFareRow> {
        val out = mutableListOf<TrainFareRow>()
        for (i in 0 until arr.length()) {
            val row = arr.optJSONObject(i) ?: continue
            val aCode = row.str("station_a_code") ?: continue
            val bCode = row.str("station_b_code") ?: continue
            val price = row.optDoubleOrNull("price_egp")?.takeIf { it > 0 } ?: continue
            out += TrainFareRow(
                pricingFileCode = row.str("pricing_file_code"),
                pricingFile = row.str("pricing_file"),
                stationACode = aCode,
                stationA = row.str("station_a"),
                stationBCode = bCode,
                stationB = row.str("station_b"),
                distanceKm = row.optDoubleOrNull("distance_km"),
                priceEgp = price,
            )
        }
        return out
    }

    private fun parseJoins(arr: JSONArray?): List<StationJoin> {
        if (arr == null) return emptyList()
        val out = mutableListOf<StationJoin>()
        for (i in 0 until arr.length()) {
            val row = arr.optJSONObject(i) ?: continue
            val code = row.str("station_code") ?: row.str("code") ?: continue
            out += StationJoin(
                stationCode = code,
                stationName = row.str("station_name") ?: row.str("station") ?: row.str("name"),
                confidence = row.str("confidence")?.lowercase(),
            )
        }
        return out
    }

    private fun JSONObject.str(key: String): String? =
        optString(key).takeIf { it.isNotBlank() && it != "null" }

    private fun JSONObject.optDoubleOrNull(key: String): Double? =
        if (has(key) && !isNull(key)) optDouble(key).takeIf { !it.isNaN() } else null
}
