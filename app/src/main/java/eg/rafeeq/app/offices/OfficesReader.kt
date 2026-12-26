package eg.rafeeq.app.offices

import java.text.Collator
import java.text.Normalizer
import java.util.Locale
import eg.rafeeq.app.core.ArabicDigits.latinDigits

/**
 * Offices directory: data, source and pure logic, ported from the legacy 2.10.58 sources
 * `src/data/officesDirectory.js` (4,444 rows, no coordinates on any row) and
 * `src/data/officialOfficePlaces.js` (978 rows, all with the official site's own coordinates),
 * shipped as the bundled asset `data/offices.json` (5,422 rows).
 *
 * The brief's "605 offices" does not match either file: 605 is the count of unique pin rows in
 * legacy `src/data/places.js` (PLACES_BY_SERVICE / EDITABLE_PLACES), all with lat/lng, 0 verified
 * (9 Dec 2026, item 21). That set's 127 hand-curated rows (office-001..office-132) live only in
 * places.js and are NOT in this asset. The asset's own counts are in its header
 * (`count`, `withCoordinates`, `coordinatesVerified`).
 *
 * Pure: no storage, no network, no Compose, no Android. The screen and the lane live above this file.
 * The JSON parser is a lane-local copy on purpose, the same convention as SchoolsJson: a lane must
 * not depend on another lane's utility to read its own asset back.
 */
data class OfficeSource(
    val url: String = "",
    val kind: String = "",
    val checkedAt: String = "",
    val linkShown: Boolean? = null,
    val linkNote: String? = null
)

/**
 * One directory row. `coordinatesVerified` is true on the 970 official rows
 * the dec10 import verified (verified 2026-11-30 against the official source
 * URL — see the asset header `officialCoordinatesVerifiedAt`); the other 8
 * official rows and all 4,444 directory rows carry no verified coordinates.
 * The asset ships the verification compactly: `coordinateSource` is dropped
 * on verified rows (the reader derives it from `sourceUrl`), the date lives
 * once in the header, and the directory note lives once in the header
 * (`directoryCoordinatesNote` = "المصدر الرسمي مش بينشر إحداثي"). A row earns
 * `coordinatesVerified = true` only with a real source (coordinateSource +
 * source URL + date); until then the UI must say the coordinates are
 * unverified and the user must confirm the address before going. Nothing here
 * invents a coordinate: directory rows carry null lat/lng.
 *
 * Sources are kept for the Profile «مصادر المعلومات» tab only. Per Ahmed's rule, the offices
 * screen itself never renders source titles or URLs inline — only the official/more-than-one-source
 * badge. `sectors`, `phonesAll` and `addresses` exist only on official insurance rows.
 */
data class Office(
    val id: String,
    val name: String,
    val cat: String = "",
    val group: String = "",
    val area: String = "",
    val address: String = "",
    val hours: String = "",
    val phone: String = "",
    val official: Boolean = false,
    val hidden: Boolean = false,
    val note: String = "",
    val lat: Double? = null,
    val lng: Double? = null,
    val coordinatesVerified: Boolean = false,
    val coordinateSource: String = "",
    /** The date the coordinates were verified ("" when unverified). Derived from the asset header when absent per row. */
    val coordinateVerifiedAt: String = "",
    /** The directory-wide note for rows without coordinates ("" when the row has coordinates). Derived from the asset header when absent per row. */
    val coordinatesNote: String = "",
    val sources: List<OfficeSource> = emptyList(),
    val sourceUrl: String = "",
    val sectors: List<String> = emptyList(),
    val phonesAll: List<String> = emptyList(),
    val addresses: List<String> = emptyList()
) {
    /** True only when the row carries usable coordinates. Directory rows never do;
     *  a NaN or out-of-range pair is not a place and must not draw a maps button. */
    val hasCoordinates: Boolean get() = lat != null && lng != null &&
        lat.isFinite() && lng.isFinite() && lat in -90.0..90.0 && lng in -180.0..180.0 &&
        !(lat == 0.0 && lng == 0.0)

    val hasVerifiedCoordinates: Boolean get() = hasCoordinates && official && coordinatesVerified && sourceCount() > 0

    /**
     * Item 21 (2026-12-09): a direct maps link at the row's real coordinates — never a name
     * search. Null when the row has no coordinates, so the screen shows no button at all.
     */
    fun mapsUrl(): String? =
        if (hasCoordinates) "https://www.google.com/maps/dir/?api=1&destination=$lat,$lng" else null

    /** The one source URL the screen may count, never display: the sources array, else sourceUrl. */
    fun sourceCount(): Int = if (sources.isNotEmpty()) sources.size else if (sourceUrl.isNotBlank()) 1 else 0
}

/** A position, or null when permission was refused or no fix is available. */
data class Coords(val lat: Double, val lng: Double)

/** Quality required before reporting which office is closest (foreground location only). */
object OfficeFixQuality {
    const val MAX_AGE_MS = 10 * 60_000L
    const val MAX_ACCURACY_M = 250f
    fun acceptable(lat: Double, lng: Double, accuracyM: Float?, timeMs: Long, nowMs: Long): Boolean =
        lat.isFinite() && lng.isFinite() && lat in -90.0..90.0 && lng in -180.0..180.0 &&
            accuracyM != null && accuracyM.isFinite() && accuracyM in 0f..MAX_ACCURACY_M &&
            timeMs > 0 && nowMs >= timeMs && nowMs - timeMs <= MAX_AGE_MS
}

/** The nearest-office block's only outside dependency. The shipped default has no fix. */
interface OfficesLocation {
    suspend fun coords(): Coords?
}

object NoOfficesLocation : OfficesLocation {
    override suspend fun coords(): Coords? = null
}

/**
 * Lane data seam. The screen never talks to a network client directly: it asks a source, so tests
 * and renders run against [FakeOfficesSource] and the shipped build gets whatever foundation wires.
 */
interface OfficesSource {
    /** True when a directory request can be made at all (offline builds answer false). */
    fun online(): Boolean

    /** The whole bundled directory. A failure here is a failed load, not an empty list. */
    suspend fun loadDirectory(): Result<List<Office>>

    /** One office's full record for the card. A failure must not touch the list. */
    suspend fun loadOffice(id: String): Result<Office>
}

object NoOfficesSource : OfficesSource {
    override fun online(): Boolean = false
    override suspend fun loadDirectory(): Result<List<Office>> =
        Result.failure(IllegalStateException("no offices source"))
    override suspend fun loadOffice(id: String): Result<Office> =
        Result.failure(IllegalStateException("no offices source"))
}

/** Test/render source. Mutable so a test can make the next call fail. */
class FakeOfficesSource(
    private var directory: List<Office> = emptyList(),
    private var cards: Map<String, Office> = emptyMap(),
    private var online: Boolean = true
) : OfficesSource {

    var directoryFailuresLeft: Int = 0
    var cardFailuresLeft: Int = 0
    var directoryCalls: Int = 0
    var cardCalls: Int = 0
        private set

    fun setDirectory(rows: List<Office>) { directory = rows }
    fun setCard(row: Office) { cards = cards + (row.id to row) }
    fun setOnline(value: Boolean) { online = value }

    override fun online(): Boolean = online

    override suspend fun loadDirectory(): Result<List<Office>> {
        directoryCalls++
        if (!online) return Result.failure(IllegalStateException("offline"))
        if (directoryFailuresLeft > 0) {
            directoryFailuresLeft--
            return Result.failure(IllegalStateException("directory failed"))
        }
        return Result.success(directory)
    }

    override suspend fun loadOffice(id: String): Result<Office> {
        cardCalls++
        if (!online) return Result.failure(IllegalStateException("offline"))
        if (cardFailuresLeft > 0) {
            cardFailuresLeft--
            return Result.failure(IllegalStateException("card failed"))
        }
        val row = cards[id] ?: directory.firstOrNull { it.id == id }
        return if (row == null) Result.failure(IllegalStateException("unknown office")) else Result.success(row)
    }
}

/**
 * The directory the app ships with: the same bundled data the legacy reads
 * (officesDirectory.js + officialOfficePlaces.js at 2.10.58, 5,422 rows). The legacy reads the
 * directory slice from Firestore when it can and falls back to the bundle; the native lane has no
 * Firestore directory yet, so this source answers from the asset on disk and needs no connection.
 * Hidden rows are kept in the asset and dropped by [OfficesLogic.filter], exactly like the legacy
 * screen's `rows.filter(r => r.cat === cat && !r.hidden)`.
 */
class BundledOfficesSource(private val readAsset: () -> String?) : OfficesSource {

    private var cached: List<Office>? = null

    override fun online(): Boolean = true

    // 4.2MB asset, 5,422 rows: read+parse must never run on the caller's
    // (main) dispatcher — the screen launches this from a composition scope.
    override suspend fun loadDirectory(): Result<List<Office>> = try {
        Result.success(kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { rows() })
    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
      catch (e: Exception) { Result.failure(e) }

    override suspend fun loadOffice(id: String): Result<Office> = try {
        Result.success(kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) {
            rows().firstOrNull { it.id == id } ?: error("unknown office " + id)
        })
    } catch (e: kotlinx.coroutines.CancellationException) { throw e }
      catch (e: Exception) { Result.failure(e) }

    private fun rows(): List<Office> {
        cached?.let { return it }
        val text = readAsset() ?: error("offices asset is missing")
        val root = OfficesJson.asObject(OfficesJson.parse(text)) ?: error("offices asset is not an object")
        // Header-level verification facts (dec10 import): the directory note
        // and the official verification date live once in the header, not on
        // every row — the reader derives the per-row values from them.
        val directoryNote = root["directoryCoordinatesNote"] as? String ?: ""
        val officialVerifiedAt = root["officialCoordinatesVerifiedAt"] as? String ?: ""
        val list = OfficesJson.asArray(root["rows"]) ?: emptyList()
        val parsed = list.mapNotNull { item ->
            val o = OfficesJson.asObject(item) ?: return@mapNotNull null
            val id = o["id"] as? String ?: return@mapNotNull null
            val name = o["name"] as? String ?: return@mapNotNull null
            if (name.isBlank()) return@mapNotNull null
            // Directory rows carry their sources array verbatim. Official rows carry a single
            // sourceUrl instead; the reader normalises it to one source entry so the Sources tab
            // can count it. The kind "official" there is a reader-level label for that single
            // official URL, not data from the source file.
            val sources = (OfficesJson.asArray(o["sources"]) ?: emptyList()).mapNotNull { s ->
                val so = OfficesJson.asObject(s) ?: return@mapNotNull null
                val url = so["url"] as? String ?: return@mapNotNull null
                OfficeSource(
                    url = url, kind = so["kind"] as? String ?: "",
                    checkedAt = so["checkedAt"] as? String ?: "",
                    linkShown = so["linkShown"] as? Boolean,
                    linkNote = so["linkNote"] as? String
                )
            }.ifEmpty {
                val url = o["sourceUrl"] as? String ?: ""
                if (url.isNotBlank()) listOf(OfficeSource(url = url, kind = "official")) else emptyList()
            }
            // coordinatesVerified = true means a person measured this pin against a source — not that a pin
            // exists (main, 23 Dec). Four Cairo labour courts carried the flag with lat and lng transposed, so
            // the badge vouched for a point 180 km away; a row we cannot vouch for must not carry it.
            val verified = o["coordinatesVerified"] as? Boolean ?: false
            val sourceUrl = o["sourceUrl"] as? String ?: ""
            val hasCoords = (o["lat"] as? Number) != null && (o["lng"] as? Number) != null
            Office(
                id = id, name = latinDigits(name),
                cat = o["cat"] as? String ?: "", group = latinDigits(o["group"] as? String ?: ""),
                area = latinDigits(o["area"] as? String ?: ""), address = latinDigits(o["address"] as? String ?: ""),
                hours = latinDigits(o["hours"] as? String ?: ""), phone = latinDigits(o["phone"] as? String ?: ""),
                official = o["official"] as? Boolean ?: false,
                hidden = o["hidden"] as? Boolean ?: false,
                note = latinDigits(o["note"] as? String ?: ""),
                lat = (o["lat"] as? Number)?.toDouble(), lng = (o["lng"] as? Number)?.toDouble(),
                coordinatesVerified = verified,
                // Verified rows carry no per-row coordinateSource in the
                // asset: the source IS the official sourceUrl. Unverified
                // rows keep their explicit stamp when present.
                coordinateSource = (o["coordinateSource"] as? String ?: "").ifEmpty {
                    if (verified && sourceUrl.isNotBlank()) sourceUrl else ""
                },
                coordinateVerifiedAt = (o["coordinateVerifiedAt"] as? String ?: "").ifEmpty {
                    if (verified) officialVerifiedAt else ""
                },
                coordinatesNote = latinDigits(o["coordinatesNote"] as? String ?: "").ifEmpty {
                    if (!hasCoords) directoryNote else ""
                },
                sources = sources, sourceUrl = sourceUrl,
                sectors = (OfficesJson.asArray(o["sectors"]) ?: emptyList()).mapNotNull { (it as? String)?.let(::latinDigits) },
                phonesAll = (OfficesJson.asArray(o["phonesAll"]) ?: emptyList()).mapNotNull { (it as? String)?.let(::latinDigits) },
                addresses = (OfficesJson.asArray(o["addresses"]) ?: emptyList()).mapNotNull { (it as? String)?.let(::latinDigits) }
            )
        }
        if (parsed.isEmpty()) error("offices asset carried no rows")
        cached = parsed
        return parsed
    }
}

object OfficesLogic {

    /** The legacy directory screen shows the first 60 rows of a slice, then the rest on demand. */
    const val PAGE_SIZE = 60
    const val ALL = "الكل"

    /**
     * UI labels for the directory's category codes. The legacy screen only names four
     * (civil/traffic/tax/courts); the rest are plain labels for the code, not source data.
     */
    // Labels match the web directory sections (OfficesDirectoryAll ORDER/EXTRA_LABEL).
    val CAT_LABELS = mapOf(
        "labour" to "مكاتب العمل", "insurance" to "التأمينات", "notary" to "الشهر العقاري",
        "health" to "الصحة", "electricity" to "الكهرباء", "traffic" to "المرور",
        "water" to "المياه", "directorate" to "المديريات", "gas" to "الغاز",
        "civil" to "الأحوال المدنية", "tax" to "الضرائب",
        "courts" to "المحاكم", "police" to "الشرطة", "rta" to "الضرائب العقارية",
        "passport" to "الجوازات", "government" to "جهات حكومية",
        "post" to "البريد", "school" to "مدارس (دليل المكاتب)",
        "ambulance" to "الإسعاف", "moss" to "التضامن الاجتماعي",
        "labour_training" to "تدريب العمالة", "labour_abroad" to "العمل بالخارج",
        "health_teaching" to "مستشفيات تعليمية"
    )

    /** Agreed section priority, same order as web OfficesDirectoryAll ORDER. */
    val CAT_PRIORITY = listOf(
        "labour", "insurance", "notary", "health", "electricity",
        "traffic", "water", "directorate", "gas", "civil", "tax"
    )

    fun catLabel(cat: String): String = CAT_LABELS[cat] ?: cat

    // ---- text keys -------------------------------------------------------

    /**
     * catalogBrowse.js:3-10 — NFKC, lower-case, strip harakat/tatweel, unify alef and ya,
     * Arabic-Indic digits to western, collapse whitespace. Same normalisation as SchoolsLogic.
     */
    private val WHITESPACE = Regex("\\s+")

    fun catalogSearchKey(value: String?): String {
        var text = Normalizer.normalize(value ?: "", Normalizer.Form.NFKC).lowercase()
        val stripped = StringBuilder()
        for (ch in text) {
            when {
                ch in '\u064B'..'\u065F' || ch == '\u0670' || ch == '\u0640' -> {}
                ch == 'أ' || ch == 'إ' || ch == 'آ' || ch == 'ٱ' -> stripped.append('ا')
                ch == 'ى' -> stripped.append('ي')
                // Egyptians type ة as ه (القاهره for القاهرة): both sides fold to ه.
                ch == 'ة' -> stripped.append('ه')
                ch == 'ؤ' -> stripped.append('و')
                ch == 'ئ' -> stripped.append('ي')
                ch in '٠'..'٩' -> stripped.append(('0' + (ch - '٠')))
                ch in '۰'..'۹' -> stripped.append(('0' + (ch - '۰')))
                else -> stripped.append(ch)
            }
        }
        text = stripped.toString()
        return text.replace(WHITESPACE, " ").trim()
    }

    /** The query matches name, governorate/region, area, address and category label, like legacy. */
    fun officeSearchKey(office: Office): String {
        val joined = listOf(office.name, office.group, office.area, office.address, catLabel(office.cat))
            .filter { it.isNotBlank() }
            .joinToString(" ")
        return catalogSearchKey(joined)
    }

    // ---- counting ----------------------------------------------------------

    /** Arabic counting: 1 مكتب، 2 مكتبين، 3-10 مكاتب، 11+ مكتب. */
    fun officeUnit(n: Int): String = when {
        n == 2 -> "مكتبين"
        n in 3..10 -> "مكاتب"
        else -> "مكتب"
    }

    // Collator is not thread-safe and this object is shared: a fresh one per sort.
    private fun arabicCollator(): Collator =
        Collator.getInstance(Locale("ar")).apply { strength = Collator.PRIMARY }

    fun sortedArabic(values: Collection<String>): List<String> {
        val collator = arabicCollator()
        return values.sortedWith { a, b -> collator.compare(a, b) }
    }

    // ---- filter chain (OfficesDirectory.jsx) ------------------------------

    /**
     * AND across category, governorate and query. Hidden rows are never shown: the legacy screen
     * filters `r.cat === cat && !r.hidden`, and the whole-directory screen keeps that rule.
     */
    fun filter(
        rows: List<Office>,
        cat: String = ALL,
        group: String = ALL,
        query: String = ""
    ): List<Office> {
        val nq = catalogSearchKey(query)
        // The chosen governorate is folded the same way the rows are, so a chip that reads «القاهرة»
        // also keeps the rows filed under «القاهره» (16 governorates are spelled more than one way).
        val gk = if (group == ALL) null else groupKey(group)
        val kept = rows.filter { o ->
            !o.hidden &&
                (cat == ALL || o.cat == cat) &&
                (gk == null || groupKey(o.group) == gk) &&
                (nq.isEmpty() || officeSearchKey(o).contains(nq))
        }
        // Governorate, then name (Muse, 24 Dec): the list was drawn in whatever order the asset holds, so the
        // first card was Hurghada while the person was in Cairo, under a button that said «أقرب مكتب لي الآن».
        // Without a confirmed location the app has no distance to order by, so it orders by the two things it
        // does know. The nearest block, when a location is confirmed, is a separate answer above this list.
        // An explicit Comparator, because the real bug was mine and not the compiler's: officeSearchKey takes
        // an Office and I passed it a.name, so build-check #971 and compile-check #290 both said «inferred type
        // is String but Office was expected» and I read it as an inference problem twice. Ordering by the
        // folded NAME is also what «governorate then name» means; officeSearchKey folds the whole row.
        return kept.sortedWith(
            Comparator { a: Office, b: Office ->
                val byGroup = groupKey(a.group).compareTo(groupKey(b.group))
                if (byGroup != 0) byGroup else catalogSearchKey(a.name).compareTo(catalogSearchKey(b.name))
            },
        )
    }

    /** Any filter change resets paging to the first page; this is the one place that decides it. */
    fun page(rows: List<Office>, visibleCount: Int = PAGE_SIZE): List<Office> =
        rows.take(visibleCount.coerceAtLeast(0))

    fun nextVisibleCount(current: Int): Int = current + PAGE_SIZE

    fun hasMore(rows: List<Office>, visibleCount: Int): Boolean = rows.size > visibleCount

    fun remaining(rows: List<Office>, visibleCount: Int): Int = (rows.size - visibleCount).coerceAtLeast(0)

    /** Options come only from rows that match the other active filters, so no option leads to an empty list. */
    fun catOptions(rows: List<Office>, group: String = ALL, query: String = ""): List<String> {
        val nq = catalogSearchKey(query)
        val gk = if (group == ALL) null else groupKey(group)
        val codes = linkedSetOf<String>()
        for (o in rows) {
            if (o.hidden || o.cat.isBlank()) continue
            if (gk != null && groupKey(o.group) != gk) continue
            if (nq.isNotEmpty() && !officeSearchKey(o).contains(nq)) continue
            codes.add(o.cat)
        }
        // Returned as codes (the filter compares codes); agreed priority first
        // (عمل، تأمينات، شهر عقاري، صحة، كهرباء، مرور، مياه، مديريات، غاز…),
        // the rest by Arabic label.
        val collator = arabicCollator()
        return listOf(ALL) + codes.sortedWith { a, b ->
            val pa = CAT_PRIORITY.indexOf(a).let { if (it < 0) Int.MAX_VALUE else it }
            val pb = CAT_PRIORITY.indexOf(b).let { if (it < 0) Int.MAX_VALUE else it }
            if (pa != pb) pa.compareTo(pb) else collator.compare(catLabel(a), catLabel(b))
        }
    }

    fun groupOptions(rows: List<Office>, cat: String = ALL, query: String = ""): List<String> {
        val nq = catalogSearchKey(query)
        // One option per folded spelling. The bundled file carries 106 spellings of 88 governorates:
        // «القاهرة» and «القاهره», «أسوان» and «اسوان», «الإسكندرية»/«الاسكندرية»/«الاسكندريه». Listing
        // them raw put two chips for one governorate on the filter, and picking either showed half its offices.
        // The label is the spelling most rows use, so the chip reads the way the data mostly writes it.
        val spellings = LinkedHashMap<String, LinkedHashMap<String, Int>>()
        for (o in rows) {
            if (o.hidden || o.group.isBlank()) continue
            if (cat != ALL && o.cat != cat) continue
            if (nq.isNotEmpty() && !officeSearchKey(o).contains(nq)) continue
            val per = spellings.getOrPut(groupKey(o.group)) { LinkedHashMap() }
            per[o.group] = (per[o.group] ?: 0) + 1
        }
        val labels = spellings.values.mapNotNull { per -> per.maxByOrNull { it.value }?.key }
        return listOf(ALL) + sortedArabic(labels)
    }

    /**
     * The key a governorate is grouped and filtered by: the same folding the search uses, so «أ»/«ا», «ة»/«ه»
     * and «ى»/«ي» spellings of one name are one option and one result set, never two.
     */
    fun groupKey(value: String?): String = catalogSearchKey(value)

    // ---- nearest -----------------------------------------------------------

    /** Great-circle distance in km, the same formula placesSchema.haversineKm uses. */
    fun haversineKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 6371.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
            Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) * Math.sin(dLng / 2) * Math.sin(dLng / 2)
        // Near-antipodal points can push `a` a hair past 1; sqrt(1-a) was NaN there.
        val clamped = a.coerceIn(0.0, 1.0)
        return r * 2 * Math.atan2(Math.sqrt(clamped), Math.sqrt(1 - clamped))
    }

    /**
     * The closest visible office with verified coordinates, rounded to one decimal.
     * Rows without coordinates (the whole 4,444-row directory) can never be nearest — the legacy
     * directory is a plain list with no map pins, and this keeps it that way.
     */
    fun nearest(rows: List<Office>, at: Coords): Pair<Office, Double>? {
        if (!at.lat.isFinite() || !at.lng.isFinite() || at.lat !in -90.0..90.0 || at.lng !in -180.0..180.0) return null
        var best: Office? = null
        var min = Double.MAX_VALUE
        rows.forEach { office ->
            if (office.hidden || !office.hasVerifiedCoordinates) return@forEach
            val lat = office.lat
            val lng = office.lng
            if (office.hasCoordinates && lat != null && lng != null) {
                val km = haversineKm(at.lat, at.lng, lat, lng)
                if (km < min) {
                    min = km
                    best = office
                }
            }
        }
        val found = best ?: return null
        return found to Math.round(min * 10.0) / 10.0
    }

    fun formatKm(km: Double?): String {
        if (km == null || !km.isFinite() || km < 0) return ""
        val scaled = Math.round(km * 10.0)
        return "${scaled / 10}.${Math.abs(scaled % 10)}"
    }
}

/** Small JSON reader for the offices asset payload `{ "count": ..., "rows": [ {..}, .. ] }`. */
object OfficesJson {

    fun parse(text: String?): Any? = runCatching { Reader(text ?: "").readValue() }.getOrNull()

    fun asObject(value: Any?): Map<String, Any?>? = value as? Map<String, Any?>

    fun asArray(value: Any?): List<Any?>? = value as? List<Any?>

    private class Reader(private val text: String) {
        private var index = 0

        fun readValue(): Any? {
            skipSpace()
            if (index >= text.length) return null
            return when (val ch = text[index]) {
                '{' -> readObject()
                '[' -> readArray()
                '"' -> readString()
                't' -> readWord("true", true)
                'f' -> readWord("false", false)
                'n' -> readWord("null", null)
                else -> if (ch == '-' || ch.isDigit()) readNumber() else error("unexpected '$ch' at $index")
            }
        }

        private fun readWord(word: String, value: Any?): Any? {
            require(text.startsWith(word, index)) { "expected $word at $index" }
            index += word.length
            return value
        }

        private fun readObject(): Map<String, Any?> {
            val out = LinkedHashMap<String, Any?>()
            index++ // {
            skipSpace()
            if (index < text.length && text[index] == '}') { index++; return out }
            while (index < text.length) {
                skipSpace()
                val key = readString()
                skipSpace()
                require(index < text.length && text[index] == ':') { "expected : at $index" }
                index++
                out[key] = readValue()
                skipSpace()
                when {
                    index >= text.length -> error("unterminated object")
                    text[index] == ',' -> index++
                    text[index] == '}' -> { index++; return out }
                    else -> error("expected , or } at $index")
                }
            }
            error("unterminated object")
        }

        private fun readArray(): List<Any?> {
            val out = ArrayList<Any?>()
            index++ // [
            skipSpace()
            if (index < text.length && text[index] == ']') { index++; return out }
            while (index < text.length) {
                out.add(readValue())
                skipSpace()
                when {
                    index >= text.length -> error("unterminated array")
                    text[index] == ',' -> index++
                    text[index] == ']' -> { index++; return out }
                    else -> error("expected , or ] at $index")
                }
            }
            error("unterminated array")
        }

        private fun readString(): String {
            require(index < text.length && text[index] == '"') { "expected \" at $index" }
            index++
            val out = StringBuilder()
            while (index < text.length) {
                val ch = text[index++]
                when {
                    ch == '"' -> return out.toString()
                    ch == '\\' -> {
                        val esc = text[index++]
                        when (esc) {
                            '"' -> out.append('"')
                            '\\' -> out.append('\\')
                            '/' -> out.append('/')
                            'b' -> out.append('\b')
                            'f' -> out.append('\u000C')
                            'n' -> out.append('\n')
                            'r' -> out.append('\r')
                            't' -> out.append('\t')
                            'u' -> {
                                out.append(text.substring(index, index + 4).toInt(16).toChar())
                                index += 4
                            }
                            else -> error("bad escape at $index")
                        }
                    }
                    else -> out.append(ch)
                }
            }
            error("unterminated string")
        }

        private fun readNumber(): Double {
            val start = index
            if (text[index] == '-') index++
            while (index < text.length && (text[index].isDigit() || text[index] == '.' || text[index] == 'e' || text[index] == 'E' || text[index] == '+' || text[index] == '-')) index++
            return text.substring(start, index).toDouble()
        }

        private fun skipSpace() {
            while (index < text.length && text[index].isWhitespace()) index++
        }
    }
}
