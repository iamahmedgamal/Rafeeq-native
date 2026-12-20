package eg.rafeeq.app.transit

import eg.rafeeq.app.i18n.ExpensesChrome
import eg.rafeeq.app.i18n.TransitServicesChrome
import java.net.URI
import java.time.LocalDate
import kotlin.math.*

typealias JMap = Map<String, Any?>

object Validation {
    fun isValidHttpsUrl(v: Any?): Boolean {
        if (v !is String) return false
        return try { val u = URI(v.trim().let { if (it != v) return false else it }); u.scheme == "https" && !u.host.isNullOrEmpty() && u.userInfo == null } catch (e: Exception) { false }
    }
    fun isValidIsoDate(v: Any?): Boolean {
        if (v !is String || !Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(v)) return false
        return try { LocalDate.parse(v).toString() == v } catch (e: Exception) { false }
    }
    fun isoMs(v: String): Long = LocalDate.parse(v).toEpochDay() * 86_400_000L
}

object DateFormat {
    private val ISO = Regex("(?<![\\d-])(\\d{4})-(\\d{2})-(\\d{2})(?![\\dT])")
    fun dmy(v: String): String = ISO.replace(v) { "${it.groupValues[3]}/${it.groupValues[2]}/${it.groupValues[1]}" }

    private val AR_MONTHS = eg.rafeeq.app.i18n.GregorianMonths.ARABIC
    private val DMY = Regex("^(\\d{1,2})/(\\d{1,2})/(\\d{4})$")

    /**
     * «١٩ ديسمبر ٢٠٢٦», or «النهارده، ١٩ ديسمبر ٢٠٢٦» for today. The trains card printed the raw ISO
     * «2026-12-19» and the SuperJet card printed «19-12-2026», two shapes of the same day on two tabs of one
     * screen, and neither is how a date is written in Arabic (main, 19 Dec). One function, both cards.
     */
    /** «17 ديسمبر» — the day and month alone, for a line that has no room for the year. */
    fun travelDayShort(date: java.time.LocalDate): String {
        val month = eg.rafeeq.app.i18n.GregorianMonths.of(date.monthValue)?.let { ExpensesChrome.tr(it) }
            ?: date.monthValue.toString()
        return "${eg.rafeeq.app.core.ArabicDigits.of(date.dayOfMonth)} $month"
    }

    fun travelDay(date: java.time.LocalDate, today: java.time.LocalDate): String {
        val month = eg.rafeeq.app.i18n.GregorianMonths.of(date.monthValue)?.let { ExpensesChrome.tr(it) }
            ?: date.monthValue.toString()
        // The year is printed only when it is not this one: «النهارده، 19 ديسمبر» fits the SuperJet chip, while
        // «النهارده، 19 ديسمبر 2026» was cut to «19 دي» in Ahmed's video (frame 150, 19 Dec) — a clipped word is
        // worse than a missing year the reader can infer from «النهارده».
        val year = if (date.year == today.year) "" else " " + eg.rafeeq.app.core.ArabicDigits.of(date.year)
        val stamp = "${eg.rafeeq.app.core.ArabicDigits.of(date.dayOfMonth)} $month$year"
        // Today is «النهارده» and nothing else (shot 43-superjet on eae557f9, 19 Dec): the chip is one third of a row
        // and «النهارده، 19 ديسمبر» still ended in «19 د…». A date that is today does not need to be told twice.
        return if (date == today) TransitServicesChrome.tr("النهارده") else stamp
    }

    /** dateFormat.js:124 arDate - «24 نوفمبر 2026»: a day in words, because 24/11 reads as April to half the people who see it. */
    fun ar(v: String): String {
        val iso = Regex("(?<![\\d-])(\\d{4})-(\\d{2})-(\\d{2})(?![\\dT])").find(v)?.let {
            Triple(it.groupValues[1].toIntOrNull(), it.groupValues[2].toIntOrNull(), it.groupValues[3].toIntOrNull())
        }
        val typed = DMY.find(v.trim())?.let { Triple(it.groupValues[3].toIntOrNull(), it.groupValues[2].toIntOrNull(), it.groupValues[1].toIntOrNull()) }
        val (y, mo, d) = iso ?: typed ?: return v
        if (y == null || mo == null || d == null || mo !in 1..12) return v
        // The copy of this list that lived here had lost the tr() the others had, so the English build printed
        // «12 يناير 2026» on transit dates. Same dictionary as expenses: it is the one that has the months.
        return eg.rafeeq.app.i18n.GregorianMonths.dateAr(d, mo, y) ?: v
    }
}

object RoutePrice {
    private val ISO = Regex("^\\d{4}-\\d{2}-\\d{2}$")
    private fun num(v: Any?): Double? = when (v) { is Double -> v; is String -> v.trim().let { if (it.isEmpty()) 0.0 else it.toDoubleOrNull() }; is Boolean -> if (v) 1.0 else 0.0; else -> null }
    fun hasRoutePrice(r: JMap?) = r != null && r["startFrom"] != null
    /**
     * A published date as its day. The web stamps newer reads with a full ISO instant ("2026-12-20T03:03:39.399Z")
     * where an older publish carried "2026-12-20"; both name the same day, and refusing the instant made every bus
     * price on 20 December come out empty (the shipped-snapshot test caught it, 20 Dec). A value that carries no day
     * at all is still refused — this normalises, it does not invent.
     */
    fun day(v: Any?): String {
        val s = (v as? String)?.trim().orEmpty()
        return if (s.length >= 10 && ISO.matches(s.take(10))) s.take(10) else ""
    }

    fun routePriceValid(r: JMap?): Boolean {
        if (!hasRoutePrice(r)) return false
        val n = num(r!!["startFrom"]) ?: return false
        return n.isFinite() && n > 0 && day(r["priceTravelDate"]).isNotEmpty() && day(r["priceFetchedAt"]).isNotEmpty()
    }
    private fun dmy(d: String) = d.split("-").reversed().joinToString("/")
    private fun fmtNum(n: Double): String = if (n == floor(n) && abs(n) < 1e15) n.toLong().toString() else n.toString()
    fun routePriceLabel(r: JMap?): String {
        if (!routePriceValid(r)) return ""
        val row = r ?: return ""
        val cls = (row["priceClass"] as? String)?.takeIf { it.isNotEmpty() }?.let { " ($it)" } ?: ""
        val start = num(row["startFrom"]) ?: return ""
        // Read-date is source filler («حسابي» > «مصادر المعلومات»); the
        // not-a-fixed-price warning stays.
        return TransitServicesChrome.tr("أرخص سعر ظاهر: من {lo} ج{class} لرحلة يوم {date}", mapOf("lo" to fmtNum(start), "class" to cls, "date" to dmy(day(row["priceTravelDate"])))) + TransitServicesChrome.tr(". مش سعر ثابت، بيتغير حسب اليوم والدرجة.")
    }
}

object Hubs {
    fun normalize(row: JMap?, index: Int = 0): JMap {
        val src = row ?: emptyMap()
        val routes = (src["routes"] as? List<*>) ?: (src["lines"] as? List<*>) ?: emptyList<Any?>()
        val out = LinkedHashMap(src)
        out["routes"] = routes.filterIsInstance<String>()
        out["locationLabel"] = jsOr(src["city"], jsOr(src["area"], ""))
        out["uiKey"] = "${jsOr(src["id"], "legacy-hub")}-$index"
        return out
    }
    private fun truthy(v: Any?) = !(v == null || v == false || v == "" || v == 0.0)
    private fun jsOr(a: Any?, b: Any?): Any? = if (truthy(a)) a else b
    fun matchesCity(hub: JMap, city: String): Boolean =
        city == "الكل" || (if (truthy(hub["city"])) hub["city"] == city else (hub["area"] as? String)?.contains(city) == true)
    fun matchesSearch(hub: JMap, query: Any?): Boolean {
        val needle = (query?.toString() ?: "").trim().lowercase()
        if (needle.isEmpty()) return true
        val routes = (hub["routes"] as? List<*>)?.joinToString(",") { it?.toString() ?: "" } ?: ""
        val s = "${(hub["hub"] as? String) ?: ""} ${(hub["city"] as? String) ?: ""} ${(hub["area"] as? String) ?: ""} $routes".lowercase()
        return s.contains(needle)
    }
}

object Moderation {
    val ROUTE_STATUSES: Map<String, Pair<String, String>> = linkedMapOf(
        "unconfirmed" to ("اقتراح مستخدمين" to "gold"), "community_confirmed" to ("مؤكد مجتمعياً" to "emerald"),
        "needs_review" to ("يحتاج مراجعة" to "coral"), "verified" to ("راجعه فريق رفيق" to "emerald"),
        "stale" to ("بيانات قديمة" to "neutral"), "rejected" to ("مرفوض" to "coral"))
    val REPORT_REASONS: List<Pair<String, String>> = listOf(
        "inaccurate" to "معلومات المسار غير دقيقة", "fare_change" to "تغيير في الأجرة / التعريفة", "cancelled" to "الخط توقف أو اتلغى",
        "stops_changed" to "تغيير في المحطات أو الوقفات", "outdated" to "معلومات قديمة أو مشبوهة")
    fun makeVoteId(routeId: String, version: Double?, uid: String): String {
        val v = if (version == null || version.isNaN() || version == 0.0) 1.0 else version
        return "${routeId}_v${if (v == floor(v)) v.toLong().toString() else v.toString()}_$uid"
    }
    fun computeNextRouteStatus(current: String?, confirm: Int = 0, report: Int = 0): String {
        if (current == "verified" || current == "rejected") return current
        if (report >= 2) return "needs_review"
        if (confirm >= 3 && report == 0) return "community_confirmed"
        return "unconfirmed"
    }
    fun canSubmitTransitAction(lastMs: Long?, nowMs: Long, cooldownMs: Long = 30_000): Boolean =
        if (lastMs == null || lastMs == 0L) true else nowMs - lastMs >= cooldownMs
    fun fareReviewed(r: JMap?): Boolean {
        val fare = r?.get("fare")
        if (fare == null || fare == "" || fare == false || fare == 0.0) return false
        @Suppress("UNCHECKED_CAST") val fr = r["fareReview"] as? JMap ?: return false
        if (!truthy(fr["verifiedAt"]) || !truthy(fr["evidence"])) return false
        return fr["fare"] == str(fare).trim()
    }
    private fun truthy(v: Any?) = !(v == null || v == false || v == "" || v == 0.0)
    private fun str(v: Any?): String = if (v is Double) (if (v == floor(v)) v.toLong().toString() else v.toString()) else v.toString()
}

object MetroPresentation {
    data class Leg(val line: String?, val stations: List<String>)
    fun legs(steps: List<Step>): List<Leg> {
        val legs = ArrayList<Leg>(); val st = ArrayList<MutableList<String>>()
        for (i in 0 until steps.size - 1) {
            val line = steps[i + 1].line
            if (legs.isNotEmpty() && legs.last().line == line) st.last().add(steps[i + 1].station)
            else { val l = mutableListOf(steps[i].station, steps[i + 1].station); st.add(l); legs.add(Leg(line, l)) }
        }
        return legs
    }
    val LINE_LABEL = mapOf("line1" to "الخط الأول", "line2" to "الخط الثاني", "line3" to "الخط الثالث", "line4" to "الخط الرابع")
    val LINE_COLOR = mapOf("line1" to 0xFF2563EB, "line2" to 0xFFDC2626, "line3" to 0xFF168B78, "line4" to 0xFFB45309)
}

/**
 * The metro line ids, written once. Three maps key off them: [MetroPresentation.LINE_LABEL] (what the screen
 * calls the line), [MetroPresentation.LINE_COLOR] (the dot colour), and [PACE] (how the solver schedules it).
 * A fifth line added to one map and not the others would draw with no colour, or be scheduled at the fallback
 * pace, and nothing would say so - MetroLinesTest holds the three maps to this list.
 */
object MetroLines {
    val IDS = listOf("line1", "line2", "line3", "line4")

    /** Minutes per hop, as the legacy solver measured them; line4 keeps the solver's old fallback value. */
    val PACE = mapOf("line1" to 2.32, "line2" to 2.0, "line3" to 2.15, "line4" to 2.2)
}

object Catalog {
    fun searchKey(v: Any?): String {
        var s = java.text.Normalizer.normalize(v?.toString() ?: "", java.text.Normalizer.Form.NFKC).lowercase()
        s = s.replace(Regex("[\\u064B-\\u065F\\u0670\\u0640]"), "").replace(Regex("[أإآٱ]"), "ا").replace('ى', 'ي')
        val sb = StringBuilder()
        for (c in s) sb.append(if (c in '٠'..'٩' || c in '۰'..'۹') (c.code and 15).digitToChar() else c)
        return sb.toString().replace(Regex("\\s+"), " ").trim()
    }
    fun hasCoordinates(item: JMap?): Boolean {
        fun ok(v: Any?, max: Double) = (v is Double || (v is String && v.trim().isNotEmpty())) && (if (v is Double) v else (v as String).toDoubleOrNull())?.let { it.isFinite() && abs(it) <= max } == true
        return ok(item?.get("lat"), 90.0) && ok(item?.get("lng"), 180.0)
    }
    fun trainDeparturePeriod(value: Any?): String? {
        val time = (value?.toString() ?: "").let { s -> buildString { for (c in s) append(if (c in '٠'..'٩' || c in '۰'..'۹') (c.code and 15).digitToChar() else c) } }
        val m = Regex("^\\s*(\\d{1,2}):(\\d{2})\\s*([صم]|am|pm)?\\s*$", RegexOption.IGNORE_CASE).find(time) ?: return null
        val hour = m.groupValues[1].toInt(); val minute = m.groupValues[2].toInt(); val period = m.groupValues[3]
        if (minute >= 60 || (if (period.isNotEmpty()) hour < 1 || hour > 12 else hour > 23)) return null
        val h24 = if (period.isNotEmpty()) hour % 12 + (if (Regex("م|pm", RegexOption.IGNORE_CASE).containsMatchIn(period)) 12 else 0) else hour
        return if (h24 < 6) "dawn" else if (h24 < 12) "morning" else if (h24 < 18) "afternoon" else "night"
    }
    data class TrainLeg(val scheduled: Boolean, val dep: Any?, val arr: Any?, val stopTimes: List<Any?>, val stops: List<Any?>, val from: Any?, val to: Any?)
    @Suppress("UNCHECKED_CAST")
    fun trainLeg(train: JMap, from: String, to: String): TrainLeg? {
        val stops = (train["stops"] as? List<Any?>) ?: emptyList()
        // "all" is the UI sentinel; «الكل» stays accepted for the parity
        // fixtures and any stored legacy value.
        val fromAll = from == "all" || from == "الكل"
        val toAll = to == "all" || to == "الكل"
        val start = if (fromAll) 0 else stops.indexOf(from)
        val end = if (toAll) stops.size - 1 else (if (start < 0) stops.indexOf(to) else stops.drop(start + 1).indexOf(to).let { if (it < 0) -1 else it + start + 1 })
        if ((!fromAll || !toAll) && (start < 0 || end <= start)) return null
        val st = train["stopTimes"] as? List<Any?>
        val recorded = st != null && stops.size >= 2 && st.size == stops.size && st.indices.all { (st[it] as? JMap)?.get("station") == stops[it] }
        fun tr(v: Any?) = !(v == null || v == false || v == "" || v == 0.0)
        val scheduled = recorded && tr(train["scheduleSource"]) && tr(train["scheduleVerifiedAt"])
        return TrainLeg(scheduled,
            if (scheduled) (st!![start] as? JMap)?.get("departure") else if (start == 0) train["dep"] else "",
            if (scheduled) (st!![end] as? JMap)?.get("arrival") else if (end == stops.size - 1) train["arr"] else "",
            if (scheduled) st!! else emptyList(), stops, stops.getOrNull(start), stops.getOrNull(end))
    }
}

object Nearest {
    fun haversineKm(fLat: Double, fLng: Double, tLat: Double, tLng: Double): Double {
        fun rad(x: Double) = x * PI / 180
        val dLat = rad(tLat - fLat); val dLng = rad(tLng - fLng)
        val a = sin(dLat / 2).pow(2) + cos(rad(fLat)) * cos(rad(tLat)) * sin(dLng / 2).pow(2)
        return 6371 * 2 * atan2(sqrt(a), sqrt(1 - a))
    }
    fun mapsDirectionsUrl(lat: Double, lng: Double) = "https://www.google.com/maps/dir/?api=1&destination=${jsNum(lat)},${jsNum(lng)}"
    fun jsNum(d: Double): String = if (d == floor(d) && abs(d) < 1e15) d.toLong().toString() else d.toString()
    data class Hit(val kind: String, val label: String, val name: String, val km: Double, val url: String)
    @Suppress("UNCHECKED_CAST")
    fun across(pools: List<JMap>, lat: Double, lng: Double, perKind: Int = 1, total: Int = 3): List<Hit> {
        if (!lat.isFinite() || !lng.isFinite()) return emptyList()
        val hits = ArrayList<Hit>()
        for (pool in pools) {
            val items = ((pool["items"] as? List<Any?>) ?: emptyList()).filterIsInstance<Map<String, Any?>>().filter { Catalog.hasCoordinates(it) }
            val ranked = items.mapNotNull { i ->
                val la = (i["lat"] as? Number)?.toDouble() ?: (i["lat"] as? String)?.toDoubleOrNull() ?: return@mapNotNull null
                val lo = (i["lng"] as? Number)?.toDouble() ?: (i["lng"] as? String)?.toDoubleOrNull() ?: return@mapNotNull null
                Hit((pool["kind"] as? String) ?: "", (pool["label"] as? String) ?: "", (i["name"] as? String) ?: "", haversineKm(lat, lng, la, lo), mapsDirectionsUrl(la, lo))
            }.sortedBy { it.km }.take(max(1, perKind))
            hits.addAll(ranked)
        }
        return hits.sortedBy { it.km }.take(max(1, total))
    }
    fun distanceLabel(km: Double, lang: String = "ar"): String {
        if (!km.isFinite()) return ""
        if (km < 1) return if (lang == "en") "${jsRound(km * 1000)} m" else "${jsRound(km * 1000)} م"
        val t = String.format(java.util.Locale.ENGLISH, "%.1f", java.math.BigDecimal(km).setScale(1, java.math.RoundingMode.HALF_UP))
        return if (lang == "en") "$t km" else "$t كم"
    }
    private fun jsRound(x: Double) = floor(x + 0.5).toInt()
}
