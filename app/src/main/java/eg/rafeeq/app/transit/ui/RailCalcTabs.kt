package eg.rafeeq.app.transit.ui

import eg.rafeeq.app.i18n.TransitServicesChrome

import eg.rafeeq.app.ui.ltr

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.transit.*
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.util.HamzaFix

private const val LOG_KEY = "rfq_transit_expense_log"
private fun JMap.s(k: String) = T.strOr(this[k])

internal fun logExpense(store: KeyValueStore, label: String, cost: Any?) {
    val now = System.currentTimeMillis()
    val iso = java.time.Instant.ofEpochMilli(now).toString()
    store.set(LOG_KEY, MiniJson.write(TransitModel.logTrip(TransitModel.loadList(store.get(LOG_KEY)), label, cost, now, iso)))
}

/** Legacy sub='brt'. Source note and expense log wired; share card NOT ported. */
@Composable fun BrtTab(repo: TransitRepo, store: KeyValueStore) {
    val stations = repo.data.brtStations
    if (stations.isEmpty()) { RfCard { Muted(TransitServicesChrome.tr("محطات الأتوبيس الترددي مش متاحة دلوقتي.")) }; return }
    var q by remember { mutableStateOf("") }
    var from by remember { mutableStateOf(stations.first()) }; var to by remember { mutableStateOf(stations.getOrElse(11) { stations.last() }) }
    val solved = if (from == to) null else repo.data.solveBrtRoute(from, to)
    val shown = TransitModel.filterBrt(stations, q)
    val brt = repo.brt
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        RfCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) { Bold(TransitServicesChrome.tr(brt["name"]?.toString() ?: ""), 14); Muted(TransitServicesChrome.tr("{n} محطة · طول المسار {km} كم · يومياً 6 ص – 12 م (كل {freq} دقيقة)", mapOf("n" to stations.size, "km" to T.strOr(brt["lengthKm"]), "freq" to "5–10"))) }
                }
            Inner {
                Bold(TransitServicesChrome.tr("حاسبة مسار وتذكرة الأتوبيس الترددي (BRT)"), 12)
                SelectField(stations, from, { from = it }, { TransitServicesChrome.tr("من: {from}", mapOf("from" to TransitServicesChrome.tr(it))) })
                SelectField(stations, to, { to = it }, { TransitServicesChrome.tr("إلى: {to}", mapOf("to" to TransitServicesChrome.tr(it))) })
                if (from == to) Muted(TransitServicesChrome.tr("محطة الركوب والنزول نفس المحطة. اختار محطتين مختلفتين."))
                else if (solved != null) {
                    if (solved.fare != null) BrandPill(TransitServicesChrome.tr("التذكرة: {fare}", mapOf("fare" to ltr("${solved.fare} ج.م")))) else SoftPill(TransitServicesChrome.tr("التذكرة: غير مؤكدة رسميًا"))
                    Bold(TransitServicesChrome.tr("{count} محطة · ~{minutes} دقيقة", mapOf("count" to (solved.count), "minutes" to (solved.minutes))), 12)
                    if (solved.fare != null) SmallButton(TransitServicesChrome.tr("+ سجل التكلفة"), { logExpense(store, TransitServicesChrome.tr("ترددي BRT: {from} ← {to}", mapOf("from" to (from), "to" to (to))), solved.fare.toDouble()) })
                }
            }
            T.jmaps(brt["fares"]).forEach { f -> SoftPill("${f.s("label")}: ${f.s("price")}") }
            if (T.truthy(brt["faresNote"])) Muted(brt.s("faresNote"))
            SearchField(q, { q = it }, TransitServicesChrome.tr("ابحث باسم محطة الأتوبيس الترددي (مثال: عدلي منصور، المعادي، المريوطية)..."))
        }
        RfCard { shown.forEachIndexed { idx, s ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Body("${idx + 1}. $s", 12, bold = true, modifier = Modifier.weight(1f))
            } } }
        // Item 21 (2026-12-09): BRT stations are bare names with no coordinates — the name-search maps button
        // is gone, like every other name-search in the app. Item 13: no source name here either.
        Muted(TransitServicesChrome.tr("التعريفة المسجلة تحتاج مراجعة دورية قبل اعتمادها كسعر حالي."))
    }
}

/** Legacy sub='lrt' and 'monorail'. */
@Composable fun LrtTab(repo: TransitRepo, store: KeyValueStore, initialNet: String) {
    val nets = repo.lrtNetworks
    var net by remember { mutableStateOf(initialNet) }
    fun names(id: String): List<String> = T.jmaps(nets.firstOrNull { it["id"] == id }?.get("stations")).map { it.s("name") }.filter { it.isNotEmpty() }
    var from by remember { mutableStateOf(if (initialNet == "lrt") "عدلي منصور" else names(initialNet).firstOrNull() ?: "") }
    var to by remember { mutableStateOf(if (initialNet == "lrt") "مدينة الفنون والثقافة" else names(initialNet).let { it.getOrElse(minOf(5, it.size - 1)) { "" } }) }
    val solved = if (from == to) null else repo.data.solveLrtOrMonorailRoute(net, from, to)
    val uri = LocalUriHandler.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        RfCard {
            Bold(TransitServicesChrome.tr("حاسبة رحلات قطار العاصمة (LRT) والمونوريل"), 12)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(nets) { n -> val id = n.s("id")
                TChip(when (id) { "lrt" -> TransitServicesChrome.tr("قطار العاصمة LRT"); "monorail_east" -> TransitServicesChrome.tr("مونوريل شرق النيل"); else -> TransitServicesChrome.tr("مونوريل غرب النيل") }, net == id) { net = id; val l = names(id); from = l.firstOrNull() ?: ""; to = l.getOrElse(minOf(5, l.size - 1)) { "" } } } }
            SelectField(names(net), from, { from = it }, { TransitServicesChrome.tr("من: {from}", mapOf("from" to TransitServicesChrome.tr(it))) })
            SelectField(names(net), to, { to = it }, { TransitServicesChrome.tr("إلى: {to}", mapOf("to" to TransitServicesChrome.tr(it))) })
            if (from == to) Muted(TransitServicesChrome.tr("محطة الركوب والنزول نفس المحطة. اختار محطتين مختلفتين."))
            else if (solved != null) Inner {
                if (solved.fare == null) SoftPill(TransitServicesChrome.tr("التعريفة غير معلنة")) else BrandPill(TransitServicesChrome.tr("التذكرة: {fare}", mapOf("fare" to ltr("${solved.fare} ج.م"))))
                Bold(TransitServicesChrome.tr("{count} محطة · ~{minutes} دقيقة", mapOf("count" to (solved.count), "minutes" to (solved.minutes))), 12)
                if (solved.otherFareUnpublished) Muted(TransitServicesChrome.tr("{stations} تبادلية مع المونوريل، وتعريفة المونوريل مش معلنة على صفحة رسمية — السعر فوق تذكرة {operator} لوحده، ولو كملت بالمونوريل دي تذكرة تانية.", mapOf("stations" to solved.interchangeStations.joinToString(TransitServicesChrome.tr("، ")), "operator" to TransitServicesChrome.tr(if (net == "lrt") "القطار الكهربائي" else "المونوريل"))))
                if (solved.fare != null) SmallButton(TransitServicesChrome.tr("+ سجل التكلفة"), { logExpense(store, "${solved.from} ← ${solved.to}", solved.fare.toDouble()) })
            }
        }
        nets.forEach { n -> RfCard {
            val st = T.jmaps(n["stations"])
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { Bold(HamzaFix.fixHamza(n.s("name")) ?: n.s("name"), 14, modifier = Modifier.weight(1f), maxLines = 2); Spacer(Modifier.width(6.dp)); SoftPill(TransitServicesChrome.tr("{n} محطة", mapOf("n" to (st.size)))) }
            if (T.truthy(n["faresUnannounced"])) SoftPill(TransitServicesChrome.tr("التعريفة مش معلنة على صفحة رسمية.")) else if (n.s("fares").isNotEmpty()) SoftPill(n.s("fares"))
            if (T.truthy(n["hours"])) Muted(n.s("hours"))
            // Stations span the card's full width (the scaffold already pads
            // the screen 16dp on both sides): a wrap-content button hugs the
            // start edge — the right in Arabic — and leaves a huge void on
            // the left (46-lrt-bottom, Ahmed 2026-12-18: no shift anywhere,
            // full-width content, bottom clearance only).
            st.forEach { s -> val has = T.hasCatalogCoordinates(s["lat"], s["lng"])
                val stationName = TransitServicesChrome.tr(HamzaFix.fixHamza(s.s("name")) ?: s.s("name"))
                // The ↗ says the tap leaves the app for Maps (the same mark
                // every other external link here carries); a bare station
                // name read as a label, not as a directions button. A
                // station with no verified coordinates keeps the same
                // 48dp centred row, minus the tile and the tap, so the
                // list never alternates centred buttons with start-aligned
                // text of half the height (monorail west: 7 of 13 plain).
                if (has) SmallButton("$stationName ↗", { uri.openUri("https://www.google.com/maps/dir/?api=1&destination=${s.s("lat")},${s.s("lng")}") }, modifier = Modifier.fillMaxWidth())
                else Box(Modifier.fillMaxWidth().heightIn(min = 48.dp), contentAlignment = androidx.compose.ui.Alignment.Center) { Body(stationName, 12, bold = true) } }
        } }
    }
}
