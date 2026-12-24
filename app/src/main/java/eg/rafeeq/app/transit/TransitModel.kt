package eg.rafeeq.app.transit

import java.util.Locale
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.max

/** Pure state logic for the transit screens (ports of the filters and stores inside legacy Transit.jsx and enrSample.js). */
internal object T {
    private fun isWs(c: Char) = c.isWhitespace() || c == '\u00a0' || c == '\ufeff' || c == '\u2028' || c == '\u2029' || c == '\u202f' || c == '\u205f' || c == '\u3000' || c == '\u1680' || c in '\u2000'..'\u200a'
    fun trim(s: String): String { var a = 0; var b = s.length; while (a < b && isWs(s[a])) a++; while (b > a && isWs(s[b - 1])) b--; return s.substring(a, b) }
    fun truthy(v: Any?) = !(v == null || v == false || v == "" || v == 0.0 || (v is Double && v.isNaN()))
    // Every string the transit data layer hands out passes through here, so this is the one place the app's
    // digits rule is enforced on DATA (Ahmed, 26 Nov 20:18: no Arabic-Indic numerals anywhere but the Quran
    // text). Data files carry «٣٠٢٣» and «٩٠ ج.م»; without this they reach the screen exactly as stored, which
    // is how 42-trains-result showed a Latin time next to an Arabic-Indic fare on one card (20 Dec).
    fun str(v: Any?): String = when (v) { null -> "undefined"; is Double -> if (v == floor(v) && abs(v) < 1e15) v.toLong().toString() else v.toString(); else -> eg.rafeeq.app.core.ArabicDigits.latinDigits(v.toString()) }
    fun strOr(v: Any?): String = if (truthy(v)) str(v) else ""
    /**
     * catalogBrowse.js hasCatalogCoordinates: a coordinate pair is usable for
     * a directions link ONLY when both are finite numbers inside range
     * (lat ±90, lng ±180). A merely truthy value — a non-numeric string, a
     * NaN, a latitude of 200 — builds a broken URL, so the button must not
     * render. This is a numeric-validity check, not a verification flag:
     * verified coordinates are decided elsewhere (dec10 0d45a4d4).
     */
    fun hasCatalogCoordinates(lat: Any?, lng: Any?): Boolean {
        // A missing half is not a coordinate: number(null) is 0.0, so the
        // absence has to be caught before the numeric check.
        if (lat == null || lng == null) return false
        if (lat is String && trim(lat).isEmpty()) return false
        if (lng is String && trim(lng).isEmpty()) return false
        val la = number(lat)
        val ln = number(lng)
        if (!la.isFinite() || !ln.isFinite()) return false
        if (la !in -90.0..90.0 || ln !in -180.0..180.0) return false
        // (0, 0) is the Gulf of Guinea, never an Egyptian station: a row
        // that parsed to zero on both halves carries no real coordinate.
        return !(la == 0.0 && ln == 0.0)
    }
    fun round(x: Double) = floor(x + 0.5)
    // Safe JSON casts: a malformed/missing pack field reads as empty, never crashes.
    @Suppress("UNCHECKED_CAST") fun jmap(v: Any?): JMap = (v as? Map<String, Any?>) ?: emptyMap()
    fun jlist(v: Any?): List<Any?> = (v as? List<*>) ?: emptyList()
    fun jmaps(v: Any?): List<JMap> = jlist(v).filterIsInstance<Map<String, Any?>>()
    fun jstrings(v: Any?): List<String> = jlist(v).filterIsInstance<String>()
    fun jrows(v: Any?): List<List<Any?>> = jlist(v).filterIsInstance<List<Any?>>()
    // A data string of «٩٠» used to fall through toDoubleOrNull() as null and come back NaN — the fare read
    // as nothing at all. The digits are normalised before parsing, in the same one place as str().
    fun number(v: Any?): Double = when (v) { null -> 0.0; is Double -> v; is Boolean -> if (v) 1.0 else 0.0; is String -> { val t = eg.rafeeq.app.core.ArabicDigits.latinDigits(trim(v)); if (t.isEmpty()) 0.0 else t.toDoubleOrNull() ?: Double.NaN }; else -> Double.NaN }
}

object TransitModel {
    // Four tiers, and the fourth had no name of its own: everything over 23 stations came back as «تذكرة صفراء»,
    // the same name as the 9-station tier (main, 24 Dec). MetroFare has no fourth colour name either - its fourth
    // tier is a fare range - so the fourth tier is DESCRIBED by its range rather than given an invented colour.
    fun ticketTierName(count: Int) = when {
        count <= 9 -> "تذكرة صفراء"
        count <= 16 -> "تذكرة خضراء"
        count <= 23 -> "تذكرة حمراء"
        else -> "تذكرة ٢٤ محطة وأكثر"
    }
    fun seniorFare(fare: Int) = max(4, T.round(fare * 0.5).toInt())
    const val DISABLED_FARE = 5
    fun calcTotal(fare: Int, reg: Int, sen: Int, dis: Int) = reg * fare + sen * seniorFare(fare) + dis * DISABLED_FARE

    /** allTrains: rows whose stops are already reduced to strings. Returns (index in allTrains, leg). */
    @Suppress("UNCHECKED_CAST")
    fun filterTrains(allTrains: List<JMap>, trainQ: String, period: String, cls: String, from: String, to: String): List<Pair<Int, Catalog.TrainLeg>> {
        val q = Catalog.searchKey(trainQ)
        val out = ArrayList<Pair<Int, Catalog.TrainLeg>>()
        allTrains.forEachIndexed { i, train ->
            val values = listOf(train["no"], train["type"], train["line"]) + ((train["stops"] as? List<Any?>) ?: emptyList())
            if (!values.any { Catalog.searchKey(it).contains(q) }) return@forEachIndexed
            if (cls != "all" && !T.strOr(train["type"]).contains(cls)) return@forEachIndexed
            val leg = Catalog.trainLeg(train, from, to) ?: return@forEachIndexed
            if (period != "all" && Catalog.trainDeparturePeriod(leg.dep) != period) return@forEachIndexed
            out.add(i to leg)
        }
        return out
    }
    @Suppress("UNCHECKED_CAST")
    fun cleanTrains(trains: List<JMap>): List<JMap> = trains.map { t -> LinkedHashMap(t).also { it["stops"] = ((t["stops"] as? List<Any?>) ?: emptyList()).filterIsInstance<String>() } }
    @Suppress("UNCHECKED_CAST")
    fun railStations(allTrains: List<JMap>): List<String> =
        allTrains.flatMap { T.jstrings(it["stops"]) }.distinct().sortedWith(arabicNameOrder)
    fun filterBuses(buses: List<JMap>, q: String): List<Int> {
        val n = T.trim(q).lowercase()
        return buses.mapIndexedNotNull { i, b -> if (n.isEmpty() || "${T.str(b["no"])} ${T.str(b["type"])} ${T.str(b["route"])}".lowercase().contains(n)) i else null }
    }
    data class IcOptions(val companies: List<String>, val froms: List<String>, val tos: List<String>)
    fun intercityOptions(all: List<JMap>): IcOptions {
        fun opts(k: String) = listOf("الكل") + all.map { it[k] }.filter { T.truthy(it) }.map { it.toString() }.distinct()
        return IcOptions(opts("company"), opts("from"), opts("to"))
    }
    fun filterIntercity(all: List<JMap>, company: String, from: String, to: String, query: String): List<Int> {
        val q = T.trim(query).lowercase()
        return all.mapIndexedNotNull { i, x ->
            if (company != "الكل" && x["company"] != company) return@mapIndexedNotNull null
            if (from != "الكل" && x["from"] != from) return@mapIndexedNotNull null
            if (to != "الكل" && x["to"] != to) return@mapIndexedNotNull null
            if (q.isEmpty() || T.strOr(x["company"]).lowercase().contains(q) || T.strOr(x["route"]).lowercase().contains(q) || T.strOr(x["to"]).lowercase().contains(q)) i else null
        }
    }
    fun filterBrt(stations: List<String>, q: String): List<String> { val t = T.trim(q); return stations.filter { t.isEmpty() || it.contains(t) } }

    // ---- stores (rfq_metro_saved, rfq_metro_recent, rfq_transit_expense_log) ----
    @Suppress("UNCHECKED_CAST")
    fun loadList(raw: String?): List<JMap> = try { (MiniJson.parse(raw ?: "[]") as? List<Any?>)?.filterIsInstance<Map<String, Any?>>() ?: emptyList() } catch (e: Exception) { emptyList() }
    fun saveTrip(saved: List<JMap>, r: MetroRoute): List<JMap> {
        val id = "${r.from}_${r.to}"
        if (saved.any { it["id"] == id }) return saved
        return listOf<JMap>(linkedMapOf("id" to id, "from" to r.from, "to" to r.to, "count" to r.count.toDouble(), "fare" to r.fare.toDouble())) + saved
    }
    fun recordRecent(prev: List<JMap>, from: String, to: String): List<JMap> {
        val key = "$from←$to"
        if (prev.firstOrNull()?.get("key") == key) return prev
        return (listOf<JMap>(linkedMapOf("key" to key, "from" to from, "to" to to)) + prev.filter { it["key"] != key }).take(3)
    }
    fun logTrip(logs: List<JMap>, label: String, cost: Any?, nowMs: Long, nowIso: String): List<JMap> {
        val c = T.number(cost).let { if (it.isNaN() || it == 0.0) 0.0 else it }
        return (listOf<JMap>(linkedMapOf("id" to "tr_$nowMs", "label" to label, "cost" to c, "at" to nowIso)) + logs).take(40)
    }
    fun totalSpend(logs: List<JMap>) = logs.sumOf { T.number(it["cost"]).let { n -> if (n.isNaN()) 0.0 else n } }
}

/** Port of utils/busCatalog.js mergeBusCatalog. `nowMs` replaces Date.now(). */
object BusCatalog {
    private val TARGET = Regex("^نقل جماعي (?:\\d{1,4}|G[12])$")
    private val SPLIT = Regex("\\s+[–−—]\\s+")
    @Suppress("UNCHECKED_CAST")
    fun merge(bundled: List<JMap>, remote: List<JMap?>, nowMs: Long): List<JMap> {
        val rows = bundled.map { LinkedHashMap(it) as MutableMap<String, Any?> }.toMutableList()
        val targets = HashMap<Any?, Int>()
        for (item in remote) if (item != null && item.containsKey("targetNo")) targets[item["targetNo"]] = (targets[item["targetNo"]] ?: 0) + 1
        for (item in remote) {
            if (item == null || item["type"] != "bus") continue
            if (item.containsKey("targetNo")) {
                val tn = item["targetNo"]; val route = item["route"]
                if (tn !is String || !TARGET.matches(tn) || item["no"] != tn || route !is String || T.trim(route).isEmpty() || route.length > 450 ||
                    !Validation.isValidHttpsUrl(item["source"]) || !Validation.isValidIsoDate(item["sourceDocumentDate"]) || Validation.isoMs((item["sourceDocumentDate"] as? String) ?: "") > nowMs || targets[tn] != 1) continue
                val matches = rows.indices.filter { rows[it]["no"] == tn }
                if (matches.size != 1) continue
                val index = matches[0]
                val prevDate = rows[index]["sourceDocumentDate"]
                if (prevDate is String && prevDate > ((item["sourceDocumentDate"] as? String) ?: "")) continue
                val ce = item["contentEdit"] as? Map<String, Any?>
                val manual = ce?.get("verification") == "unconfirmed"
                if (T.truthy(item["contentEdit"])) {
                    val fields = ce?.get("fields") as? List<Any?>
                    if (ce == null || !manual || !Validation.isValidHttpsUrl(ce["sourceUrl"]) || !Validation.isValidIsoDate(ce["sourceDate"]) || Validation.isoMs((ce["sourceDate"] as? String) ?: "") > nowMs ||
                        fields == null || fields.isEmpty() || fields.any { it != "route" && it != "note" }) continue
                }
                val r = T.trim(route); val stops = r.split(SPLIT)
                val next = LinkedHashMap(rows[index])
                next["from"] = stops[0]; next["to"] = stops.last(); next["route"] = r; next["source"] = item["source"]; next["sourceDocumentDate"] = item["sourceDocumentDate"]
                next["reviewedAt"] = if (manual) "" else (if (T.truthy(item["verifiedAt"])) item["verifiedAt"] else "")
                next["currentOperationConfirmed"] = false; next.remove("fareVerifiedAt"); next.remove("scheduleVerifiedAt")
                if (manual) { next["contentEdit"] = item["contentEdit"]; next["note"] = if (item["note"] is String) item["note"] else "" }
                rows[index] = next
            } else rows.add(LinkedHashMap(item))
        }
        return rows
    }
}

/** Port of utils/enrSample.js. Data comes from transit_extra.json (ENR_SAMPLE_FARES, ENR_TIME_CONFLICTS_1124, ENR_CONFLICT_DATES). */
class EnrSample(private val fares: List<List<Any?>>, private val conflicts: Map<String, Any?>, private val conflictDates: Map<String, Any?>) {
    data class Leg(val to: String, val dep: String?, val type: String?, val classes: List<List<Any?>>, val depKnown: Boolean, val depDiffers: Boolean)
    private fun digits(s: String) = buildString { for (c in s) append(if (c in '٠'..'٩') (c.code - 1632).digitToChar() else c) }
    private val TM = Regex("^\\s*(\\d{1,2}):(\\d{2})\\s*([صم])?\\s*$")
    private fun toMinutes(v: Any?): Int? {
        val m = TM.find(digits(if (v == null) "" else T.str(v).let { if (v is String) v else it })) ?: return null
        var h = m.groupValues[1].toInt(); val min = m.groupValues[2].toInt()
        if (m.groupValues[3].isNotEmpty()) h = h % 12 + (if (m.groupValues[3] == "م") 12 else 0)
        return h * 60 + min
    }
    private fun isCairoOrigin(stop: Any?) = Regex("رمسيس|^القاهرة").containsMatchIn(T.strOr(stop))
    private fun cityOf(stop: Any?): String = if (isCairoOrigin(stop)) "القاهرة" else T.trim(T.strOr(stop).replace(Regex("\\s*\\(.*\\)\\s*$"), ""))
    private fun trainNumber(no: Any?): String = Regex("^\\s*(\\d+)").find(T.strOr(no))?.groupValues?.get(1) ?: ""
    @Suppress("UNCHECKED_CAST") private fun stopsOf(t: JMap?) = (t?.get("stops") as? List<Any?>) ?: emptyList()

    @Suppress("UNCHECKED_CAST")
    fun sampleFor(train: JMap?, allTrains: List<JMap> = emptyList()): List<Leg>? {
        if ((train?.get("contentEdit") as? Map<String, Any?>)?.get("verification") == "unconfirmed") return null
        val stops = stopsOf(train); val no = trainNumber(train?.get("no"))
        if (no.isEmpty() || stops.size < 2) return null
        val from = cityOf(stops[0]); val appDep = toMinutes(train?.get("dep"))
        val legs = ArrayList<Leg>()
        for (row in fares) {
            if (row.size < 6) continue
            val pf = row[0]; val pt = row[1] as? String ?: continue; val pno = row[2]; val pdep = row[3]; val ptype = row[4]; val classes = (row[5] as? List<*>)?.filterIsInstance<List<Any?>>() ?: continue
            if (pno != no || pf != from) continue
            if (!stops.withIndex().any { (i, s) -> i > 0 && cityOf(s) == pt }) continue
            // Both sides or nothing (enrSample.js:36-38): a row with no recorded departure is dropped, not
            // matched on number and route alone. 25 of the 219 sample rows carry no departure and 20 of the 21
            // Cairo-Aswan rows are among them, so guessing there would print a real fare against a train that
            // may not be running that day. The app keeps saying the price is not confirmed instead.
            if (!T.truthy(pdep) || appDep == null) continue
            val gap = abs((toMinutes(pdep) ?: 0) - appDep)
            if (gap > 15) continue
            legs.add(Leg(pt, pdep as? String, ptype as? String, classes, true, gap > 0))
        }
        return legs.ifEmpty { null }
    }
    fun formatClasses(classes: List<List<Any?>>) = classes.filter { it.size >= 2 }.joinToString(" · ") { "${it[0]}: ${fmt(it[1])} ج" }
    private fun fmt(v: Any?): String { val n = T.number(v); return java.text.DecimalFormat("#,##0.###", java.text.DecimalFormatSymbols(Locale.ENGLISH)).format(n) }
    private val NOT_LISTED = "محطة الوصول مش موجودة في قائمة محطات موقع الحجز وقت المراجعة (21/11/2026)، فمفيش سعر مؤكد من الموقع."
    private val NO_NUMBER = "مفيش قطار بالرقم ده في عينة الموقع الرسمي لرحلة 23/11/2026، وده مش دليل إنه مش شغال؛ السعر محتاج تأكيد."
    private val SLEEPER = "قطارات النوم مش بتتباع على موقع حجز السكة الحديد اللي اتراجع، فمفيش سعر مؤكد من هناك."
    private val NOTES = mapOf("970" to NO_NUMBER, "1110" to NO_NUMBER, "4603" to NOT_LISTED, "941" to NOT_LISTED, "939" to NOT_LISTED, "86" to SLEEPER, "87" to SLEEPER)
    @Suppress("UNCHECKED_CAST")
    fun note(train: JMap?): String {
        val no = trainNumber(train?.get("no"))
        if (no == "2032") return "محتاج تأكيد: مفيش قطار 2032 في عينة الموقع الرسمي؛ قطار القاهرة أسوان الساعة 19:00 فيها رقمه 2030."
        if (no == "2026" && Regex("^القاهرة").containsMatchIn(T.strOr(train?.get("line")))) return "محتاج تأكيد: في عينة الموقع الرسمي مفيش قطار 2026 من القاهرة للإسكندرية؛ بيظهر في الاتجاه العكسي 18:50 من الإسكندرية."
        val conflict = conflicts["$no|${T.trim(T.strOr(train?.get("dep")))}"] as? List<Any?>
        if (conflict != null) {
            val dep = conflict.getOrNull(0); val arr = conflict.getOrNull(1); val classes = (conflict.getOrNull(3) as? List<*>)?.filterIsInstance<List<Any?>>() ?: emptyList()
            val fares = if (classes.isNotEmpty()) "، والسعر ${classes.filter { it.size >= 2 }.joinToString(" · ") { "\u2066${it[0]}: ${T.str(it[1])}\u2069 ج" }}" else ""
            val sameDep = toMinutes(dep) == toMinutes(train?.get("dep"))
            val times = if (sameDep) "القيام $dep زي الدليل، والوصول $arr (الدليل ${T.trim(T.strOr(train?.get("arr")))})" else "القيام $dep والوصول $arr"
            return "موعد مختلف في موقع الحجز الرسمي لرحلة ${DateFormat.ar(T.strOr(conflictDates["tripDate"]))} (اتراجع ${DateFormat.ar(T.strOr(conflictDates["readOn"]))}): $times$fares. ده يوم واحد بس ومش بيلغي موعد الدليل، فراجع الحجز لتاريخ رحلتك."
        }
        return NOTES[no] ?: ""
    }
    fun recordFlag(train: JMap?): String {
        if (T.truthy(train?.get("sampleDate"))) return ""
        val no = trainNumber(train?.get("no"))
        if (no == "2032") return "راجع المحطة: الرقم أو الموعد"
        if (no == "2026" && Regex("^القاهرة").containsMatchIn(T.strOr(train?.get("line")))) return "راجع المحطة: الرقم أو الاتجاه"
        if (no == "965" && Regex("المنصورة").containsMatchIn(T.strOr(train?.get("line")))) return "الدرجة: راجع المحطة"
        return ""
    }
}

/**
 * The order Arabic station names are read in. `java.text.Collator("ar")` keeps أ/إ/آ as letters of
 * their own and files them before bare ا, so «أسوان» sorted ahead of «اباظه» — nobody looks for a
 * station under a separate «أ». The web sorts with `localeCompare('ar')`, which files all four alef
 * forms under «ا», and the station list has to read the same in both. Folding أإآٱ to ا, ى to ي and
 * dropping harakat and tatweel reproduces the web's order over all 650 stations; folding ة to ه does
 * NOT (seven names swap, «القاهرة (رمسيس)» and «القاهره» among them), so ة keeps its own weight.
 */
internal fun arabicSortKey(s: String): String {
    val out = StringBuilder(s.length)
    for (ch in s) when {
        ch == 'أ' || ch == 'إ' || ch == 'آ' || ch == 'ٱ' -> out.append('ا')
        ch == 'ى' -> out.append('ي')
        ch == 'ـ' -> {}
        ch in '\u064B'..'\u0652' -> {}
        ch == '\u0670' || ch in '\u0653'..'\u0655' -> {}
        else -> out.append(ch)
    }
    return out.toString()
}

/** [arabicSortKey] first, then the text itself, so two names that fold alike keep a fixed order. */
internal val arabicNameOrder = Comparator<String> { a, b ->
    val c = arabicSortKey(a).compareTo(arabicSortKey(b))
    if (c != 0) c else a.compareTo(b)
}
