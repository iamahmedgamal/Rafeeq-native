package eg.rafeeq.app.transit.trainfares

import eg.rafeeq.app.i18n.TransitServicesChrome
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
 * Rules (Ahmed: an uncertain price is removed, never guessed; rule over
 * coverage):
 * - No row, no price. Lookup returns null; UI shows no fare, not zero.
 * - Every displayed price carries the data date below it.
 * - Symmetric lookup (Instinct conditions, 2026-12-12): a row stored
 *   B->A may answer A->B ONLY when the caller supplies the asked
 *   journey's [TrainFareContext] and ALL of these hold: same
 *   pricing_file_code, identical distance, and no opposing A->B row
 *   with a different price in that same pricing file. There is NO
 *   separate class field in the fare table (verified in the pack):
 *   the class IS the pricing file itself (code + name, e.g.
 *   «ثانية–مكيفة اسباني» / «أولى–مكيفة اسباني»), so same
 *   pricing_file_code already means same class — no third key is
 *   required or read. `degrees`/`degree_groups` belong to trains,
 *   not fare rows, and are never parsed as a fare class here.
 *   Missing context, missing row field, or any mismatch = null
 *   (no price), never a best guess. The price exists in the source
 *   table with matching distance, so this is not invention; anything
 *   short of exact is uncertainty and is removed.
 * - If both directions carry rows with different prices, pricing is
 *   asymmetric: only our direction's price is shown and the reverse
 *   row is not consulted at all. Same for ambiguity inside one
 *   direction (several rows, different prices, context cannot narrow
 *   to one price): null rather than picking one.
 * - A reversed price is labelled beside the price itself in plain user
 *   language («أجرة الاتجاه العكسي»), never a footnote or tooltip.
 *   The price is never removed to keep the row clean: price and label
 *   always stay together, with the data date below like every price.
 * - Station-name lookup is exact after normalisation; a medium-confidence
 *   station_join match is flagged, never silently treated as high.
 * - Dashboard-editable data pack, never hardcoded prices.
 */
object TrainFaresPack {
    /**
     * Bundled asset path, confirmed landed as data/train-fares.json by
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
    // No fareClass: verified row shape (pricing_file_code, pricing_file,
    // station_a_code, station_a, station_b_code, station_b, distance_km,
    // price_egp) has no separate class field. The class is the pricing
    // file itself ([pricingFileCode] + [pricingFile] name).
)

/**
 * The asked journey's identity, supplied by the caller (the train/route
 * being priced). A reverse-direction row is trusted only when it matches
 * this exactly on pricing_file_code and distance (same pricing file =
 * same class; there is no separate class field to match) and no
 * opposing row in that file carries a different price. Missing code or
 * distance makes a reverse price uncertain, so it is removed, not
 * guessed. Direct-direction rows are also filtered by whatever fields
 * are given, so a row from another pricing file/distance never prices
 * this journey.
 */
data class TrainFareContext(
    val pricingFileCode: String? = null,
    val pricingFile: String? = null,
    val distanceKm: Double? = null,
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

    /**
     * Arabic label, Western digits. A reversed price carries
     * «أجرة الاتجاه العكسي» beside the price itself — plain user
     * language, not a footnote, tooltip or info icon. The data date
     * sits below the price, exactly like every other price.
     */
    fun labelAr(): String {
        val price = if (priceEgp % 1.0 == 0.0) priceEgp.toInt().toString() else priceEgp.toString()
        return if (reversed) {
            TransitServicesChrome.tr("{amount} جنيه · {label}\nبيانات {date}", mapOf("amount" to price, "label" to TransitServicesChrome.tr(REVERSED_LABEL_AR), "date" to dataDate))
        } else {
            TransitServicesChrome.tr("{amount} جنيه\nبيانات {date}", mapOf("amount" to price, "date" to dataDate))
        }
    }

    /**
     * Kept for caller compatibility; the character budget no longer
     * gates anything. A published price is never hidden to keep a row
     * clean, and its label is never dropped: this always returns the
     * full [labelAr], however crowded the row.
     */
    @Suppress("UNUSED_PARAMETER")
    fun labelArOrNull(maxChars: Int): String = labelAr()

    companion object {
        const val REVERSED_LABEL_AR = "أجرة الاتجاه العكسي"
    }
}

class TrainFareTable(
    val rows: List<TrainFareRow>,
    val joins: List<StationJoin> = emptyList(),
    val dataDate: String = TrainFaresPack.DATA_DATE,
) {
    val isEmpty: Boolean get() = rows.isEmpty()

    private val byPair: Map<Pair<String, String>, List<TrainFareRow>> =
        rows.groupBy { it.stationACode to it.stationBCode }

    private val joinByName: Map<String, StationJoin> =
        joins.mapNotNull { j -> j.stationName?.let { normalise(it) to j } }.toMap()

    private val joinByCode: Map<String, StationJoin> =
        joins.associateBy { it.stationCode }

    /**
     * Fare for a station-code pair, or null when no trustworthy row
     * exists. Never computes, interpolates or falls back to a
     * neighbouring pair; an uncertain price is removed, not guessed.
     *
     * Direct direction first: rows matching [context] (where given) with
     * a single distinct price answer, and the reverse row is then never
     * consulted — when both directions price differently, ours is the
     * only price shown. Several direct prices the context cannot narrow
     * to one = ambiguous = null.
     *
     * Reverse direction only under the exact conditions against
     * [context]: same pricing_file_code (which is also same class),
     * identical distance, and no opposing direct row with a different
     * price in that same pricing file. No context (or code/distance
     * missing on either side) = null.
     */
    fun lookupByCodes(
        fromCode: String,
        toCode: String,
        context: TrainFareContext? = null,
    ): TrainFareLookup? {
        val direct = byPair[fromCode to toCode].orEmpty()
            .filter { matchesContext(it, context, requireAll = false) }
        if (direct.isNotEmpty()) {
            val row = singlePrice(direct) ?: return null
            return TrainFareLookup(row, reversed = false, medium(fromCode, toCode), dataDate)
        }
        if (context == null) return null
        val reverse = byPair[toCode to fromCode].orEmpty()
            .filter { matchesContext(it, context, requireAll = true) }
        val row = singlePrice(reverse) ?: return null
        // Opposing-row guard: a direct row in the same pricing file
        // with a different price means pricing is asymmetric in that
        // file, so the reverse price must not answer — even when that
        // direct row itself was filtered out above (e.g. its distance
        // does not match the asked journey, so it cannot be shown
        // either). Uncertain = no price, never a guess.
        val opposingDifferentPrice = byPair[fromCode to toCode].orEmpty().any {
            it.pricingFileCode != null &&
                it.pricingFileCode == context.pricingFileCode &&
                it.priceEgp != row.priceEgp
        }
        if (opposingDifferentPrice) return null
        return TrainFareLookup(row, reversed = true, medium(fromCode, toCode), dataDate)
    }

    /**
     * Fare by station names via station_join (exact after normalisation)
     * or the names carried on the rows themselves. Unknown name = null.
     * Same symmetric conditions as [lookupByCodes].
     */
    fun lookupByNames(
        fromName: String,
        toName: String,
        context: TrainFareContext? = null,
    ): TrainFareLookup? {
        val from = codeForName(fromName) ?: return null
        val to = codeForName(toName) ?: return null
        return lookupByCodes(from, to, context)
    }

    /** The one row when all candidates agree on price; null if they differ. */
    private fun singlePrice(candidates: List<TrainFareRow>): TrainFareRow? {
        if (candidates.isEmpty()) return null
        if (candidates.map { it.priceEgp }.distinct().size > 1) return null
        return candidates.first()
    }

    /**
     * Exact-match gate. With [requireAll] (reverse direction) the context
     * must carry pricing_file_code and distance and the row must equal
     * both exactly — same pricing file is same class, there is no
     * separate class field. (A pricing-file name, when also supplied,
     * must match too.) Without it (direct direction) only the fields
     * the context actually supplies constrain the row.
     */
    private fun matchesContext(
        row: TrainFareRow,
        context: TrainFareContext?,
        requireAll: Boolean,
    ): Boolean {
        if (context == null) return !requireAll
        val ctxCode = context.pricingFileCode
        val ctxFile = context.pricingFile
        val ctxDistance = context.distanceKm
        if (requireAll && ctxCode == null) return false
        if (ctxCode != null && row.pricingFileCode != ctxCode) return false
        if (ctxFile != null && row.pricingFile != ctxFile) return false
        if (requireAll && ctxDistance == null) return false
        if (ctxDistance != null && row.distanceKm != ctxDistance) return false
        return true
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
     * Parses the fare pack. Accepted shapes (landed file uses "prices"): bare array of rows, or object carrying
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
                // Deliberately no class/degree read: the fare table has
                // no class field (class = pricing file), and
                // degrees/degree_groups describe trains, not fare rows.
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
