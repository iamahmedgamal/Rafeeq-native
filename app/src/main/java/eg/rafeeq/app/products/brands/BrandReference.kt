package eg.rafeeq.app.products.brands

import java.net.URI
import java.time.LocalDate
import java.time.format.DateTimeFormatter

/**
 * The published brand-reference document, ported from the web's `brandOverlay.js` (29 Dec 2026).
 *
 * The document is published from the dashboard and the site reads it, so a brand can be corrected without a
 * release. This is the reading half: validate the whole document, merge it over the bundled rows, and refuse the
 * document rather than half-apply it.
 *
 * The rules are the web's, in the web's order, because a reader that is merely similar splits one brand into two
 * or lets a row through that the site would refuse:
 *  - 400 rows at most; a bigger document is refused whole, never truncated.
 *  - One bad row refuses the whole document: an unknown key, a duplicate brand, a missing field.
 *  - A brand row REPLACES the bundled row with the same canonical key. Nothing here can delete a bundled row.
 *  - A «clear» tier must carry a note of at least 30 characters: a bare green label is worse than no label.
 *  - Prefixes are dropped when the evidence behind them is missing, and the verdict stands - a thin number must not
 *    take the brand's judgement down with it.
 */
object BrandReference {

    /** The published ceiling, from the web's BRAND_OVERLAY_MAX_ROWS. */
    const val MAX_ROWS = 400

    /** The tiers a verdict may rest on. The rest are drawn without a verdict and are not judgements. */
    const val KIND_BOYCOTT = "boycott"
    const val KIND_CLEAR = "clear"
    const val KIND_PRIMARY = "primary"

    /** The seventeen tiers the dashboard may publish, with the kind each one carries. */
    val TIERS: Map<String, String> = linkedMapOf(
        "not-ruled" to "unknown",
        "owner-ruling" to KIND_BOYCOTT,
        "parent-company-rule" to KIND_BOYCOTT,
        "us-parent-rule" to KIND_BOYCOTT,
        "albadeel-boycott-list" to KIND_BOYCOTT,
        "community-boycott-list" to KIND_BOYCOTT,
        "egypt-boycott-americana" to KIND_BOYCOTT,
        "egypt-local-verified" to KIND_CLEAR,
        "not-boycotted-verified" to KIND_CLEAR,
        "brand-identity" to "identity",
        "bds-priority" to KIND_PRIMARY,
        "bds-grassroots" to KIND_PRIMARY,
        "bds-pressure" to KIND_PRIMARY,
        "egypt-press-documented" to "press",
        "egypt-press-reported-list" to "press",
        "israeli-registered-subsidiary" to KIND_BOYCOTT,
        "rafeeq-verified-family-policy" to KIND_BOYCOTT,
    )

    /** A tier is a judgement only when it says one of these three things. */
    val VERDICT_KINDS: Set<String> = setOf(KIND_BOYCOTT, KIND_CLEAR, KIND_PRIMARY)

    /** The tiers whose note has to say what the verdict rests on. */
    val CLEAR_TIERS: Set<String> = setOf("egypt-local-verified", "not-boycotted-verified")

    private val ROW_KEYS = setOf("brand", "company", "tier", "source", "checkedAt", "note", "prefixes", "prefixBasis")
    private val DOC_KEYS = setOf("schemaVersion", "rows", "version", "publishedAt")
    private const val BRAND_MAX = 80
    private const val COMPANY_MAX = 140
    private const val SOURCE_MAX = 400
    private const val NOTE_MAX = 900
    private const val BASIS_SOURCE_MAX = 300
    private const val CLEAR_NOTE_MIN = 30
    private const val PREFIX_MIN_LEN = 9
    private const val PREFIX_MAX_LEN = 12
    private const val PREFIX_MAX_COUNT = 8
    private const val PREFIX_MIN_PRODUCTS = 3

    private val DAY = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    private val PREFIX = Regex("^[0-9]{$PREFIX_MIN_LEN,$PREFIX_MAX_LEN}$")

    /** One published row, after validation. */
    data class Row(
        val brand: String,
        val company: String,
        val tier: String,
        val source: String,
        val checkedAt: String,
        val note: String = "",
        val prefixes: List<String> = emptyList(),
        val prefixBasisSource: String = "",
        val prefixBasisCounts: Map<String, Int> = emptyMap(),
    ) {
        val key: String get() = BrandAliases.canonicalBrandKey(brand)
        val kind: String? get() = TIERS[tier]
        val isVerdict: Boolean get() = kind != null && kind in VERDICT_KINDS
    }

    /** What the reader got: rows, or nothing and a reason a person can read. */
    sealed class Parsed {
        data class Ok(val rows: List<Row>) : Parsed()
        /** No document at all is not a refusal: there is simply nothing to merge. */
        object Absent : Parsed()
        data class Refused(val reason: String) : Parsed()
    }

    /** The web's `aliasKey` is the merge key; this is the same string it folds a company name to. */
    private fun companyKey(value: String): String =
        value.lowercase().replace(Regex("[^a-z0-9\\u0600-\\u06FF]+"), " ").trim()

    private fun hasArabicIndicDigits(value: String): Boolean =
        value.any { it in '\u0660'..'\u0669' || it in '\u06F0'..'\u06F9' }

    /** The web's `text(value, max)`: trimmed, non-empty, short enough, and no markup, control or Arabic-Indic digits. */
    private fun text(value: String?, max: Int): String? {
        val trimmed = value?.trim() ?: return null
        if (trimmed.isEmpty() || trimmed.length > max) return null
        if (trimmed.any { it == '<' || it == '>' || it.code < 0x20 }) return null
        if (hasArabicIndicDigits(trimmed)) return null
        return trimmed
    }

    /** The web's `day(value)`: a real calendar day that round-trips, so «2026-02-31» is not a date. */
    private fun day(value: String?): Boolean {
        if (value == null || !DAY.matches(value)) return false
        return runCatching { LocalDate.parse(value, DateTimeFormatter.ISO_LOCAL_DATE) }.isSuccess
    }

    private fun httpsUrl(value: String): String? {
        val uri = runCatching { URI(value) }.getOrNull() ?: return null
        if (uri.scheme != "https") return null
        if (!uri.userInfo.isNullOrEmpty()) return null
        return uri.toString()
    }

    /** Prefixes, or null when the list itself is unusable (which refuses the row). */
    private fun cleanPrefixes(values: List<String>?): List<String>? {
        if (values == null) return emptyList()
        if (values.size > PREFIX_MAX_COUNT) return null
        val out = LinkedHashSet<String>()
        for (value in values) {
            if (!PREFIX.matches(value)) return null
            out.add(value)
        }
        return out.toList()
    }

    /**
     * One row, or null when it is not a row this build may use. [today] is passed in so the "not in the future" rule
     * is testable and does not depend on the machine's clock.
     */
    fun row(raw: Map<String, Any?>, today: LocalDate = LocalDate.now()): Row? {
        if (raw.keys.any { it !in ROW_KEYS }) return null
        val brand = text(raw["brand"] as? String, BRAND_MAX) ?: return null
        val company = text(raw["company"] as? String, COMPANY_MAX) ?: return null
        val tier = raw["tier"] as? String ?: return null
        if (tier !in TIERS) return null
        if (BrandAliases.canonicalBrandKey(brand).isEmpty()) return null
        val source = text(raw["source"] as? String, SOURCE_MAX) ?: return null
        val url = httpsUrl(source) ?: return null
        val checkedAt = raw["checkedAt"] as? String ?: return null
        if (!day(checkedAt)) return null
        if (checkedAt > today.toString()) return null

        var note = ""
        val rawNote = raw["note"] as? String
        if (rawNote != null && rawNote.isNotEmpty()) {
            note = text(rawNote, NOTE_MAX) ?: return null
        }

        var prefixes = emptyList<String>()
        var basisSource = ""
        var basisCounts = emptyMap<String, Int>()
        if (raw.containsKey("prefixes")) {
            @Suppress("UNCHECKED_CAST")
            val list = (raw["prefixes"] as? List<Any?>)?.map { it as? String ?: return null } ?: return null
            val cleaned = cleanPrefixes(list) ?: return null
            if (cleaned.isNotEmpty()) {
                // The basis is what makes a prefix evidence. Without it the number is dropped and the verdict stays.
                val basis = raw["prefixBasis"] as? Map<*, *>
                val basisText = (basis?.get("source") as? String)?.let { text(it, BASIS_SOURCE_MAX) }
                val counts = basis?.get("counts") as? Map<*, *>
                val supported = basisText != null && counts != null &&
                    counts.keys.size == cleaned.size &&
                    cleaned.all { counts.containsKey(it) } &&
                    cleaned.all { p -> (counts[p] as? Int)?.let { it >= PREFIX_MIN_PRODUCTS } == true }
                if (supported) {
                    // `supported` is a Boolean, so the compiler cannot carry "basisText is not null" out of it:
                    // the two reads below are what the check above proved.
                    val source = basisText ?: return null
                    val countMap = counts ?: return null
                    prefixes = cleaned
                    basisSource = source
                    basisCounts = cleaned.associateWith { countMap[it] as Int }
                }
            }
        }

        // A green label with nothing behind it is worse than no label at all.
        if (tier in CLEAR_TIERS && note.length < CLEAR_NOTE_MIN) return null

        return Row(brand, company, tier, url, checkedAt, note, prefixes, basisSource, basisCounts)
    }

    /** The web's `mergeBrandReference`: rows replace by canonical key, and nothing is ever removed. */
    fun merge(bundled: List<Row>, overlay: List<Row>): List<Row> {
        if (overlay.isEmpty()) return bundled
        val replaced = overlay.map { it.key }.toSet()
        return bundled.filter { it.key !in replaced } + overlay
    }

    /**
     * The web's `brandPrefixConflicts`. A prefix claimed by two different brands, a prefix on a row with no verdict,
     * or a company whose rows disagree about the verdict is a conflict, and a conflicted document is refused.
     */
    fun prefixConflicts(rows: List<Row>): List<String> {
        val problems = LinkedHashSet<String>()
        val claims = rows.flatMap { row -> row.prefixes.map { row to it } }
        for ((row, prefix) in claims) {
            if (!row.isVerdict) problems.add("${row.brand}: prefix $prefix on a row without a verdict")
            val sameCompany = rows.filter { companyKey(it.company) == companyKey(row.company) }
            if (sameCompany.any { it.kind != row.kind }) {
                problems.add("${row.brand}: company has rows with different verdict kinds")
            }
        }
        for (i in claims.indices) for (j in i + 1 until claims.size) {
            val (a, ap) = claims[i]
            val (b, bp) = claims[j]
            if (a.key != b.key && (ap.startsWith(bp) || bp.startsWith(ap))) {
                problems.add("${a.brand} and ${b.brand} share prefix $ap")
            }
        }
        return problems.toList()
    }

    /**
     * The whole document. A refusal is total: the caller keeps the bundled rows and says why.
     * [today] exists for the same reason as in [row] - the future-date rule has to be testable.
     */
    fun parse(raw: Any?, today: LocalDate = LocalDate.now()): Parsed {
        if (raw == null) return Parsed.Absent
        val map = raw as? Map<*, *> ?: return Parsed.Refused("the document is not an object")
        if (map.keys.any { (it as? String) !in DOC_KEYS }) return Parsed.Refused("the document has a key this build does not know")
        if ((map["schemaVersion"] as? Int) != 1) return Parsed.Refused("schemaVersion is not 1")
        val rawRows = map["rows"] as? List<*> ?: return Parsed.Refused("rows is not a list")
        if (rawRows.size > MAX_ROWS) return Parsed.Refused("${rawRows.size} rows is over the $MAX_ROWS ceiling")
        val rows = ArrayList<Row>(rawRows.size)
        val seen = HashSet<String>()
        for ((index, entry) in rawRows.withIndex()) {
            val rowMap = namedMap(entry) ?: return Parsed.Refused("row ${index + 1} is not an object")
            val row = row(rowMap, today) ?: return Parsed.Refused("row ${index + 1} is not valid")
            if (!seen.add(row.key)) return Parsed.Refused("row ${index + 1} repeats the brand ${row.brand}")
            rows.add(row)
        }
        return Parsed.Ok(rows)
    }

    /** A JSON object with string keys, or null when it is not one. */
    private fun namedMap(value: Any?): Map<String, Any?>? {
        val map = value as? Map<*, *> ?: return null
        val out = LinkedHashMap<String, Any?>(map.size)
        for ((k, v) in map) {
            val name = k as? String ?: return null
            out[name] = v
        }
        return out
    }
}
