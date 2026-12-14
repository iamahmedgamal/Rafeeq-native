package eg.rafeeq.app.transit.ui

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
import eg.rafeeq.app.ui.kit.RfChip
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
    if (stations.isEmpty()) { RfCard { Muted("محطات الأتوبيس الترددي مش متاحة دلوقتي.") }; return }
    var q by remember { mutableStateOf("") }
    var from by remember { mutableStateOf(stations.first()) }; var to by remember { mutableStateOf(stations.getOrElse(11) { stations.last() }) }
    val solved = repo.data.solveBrtRoute(from, to)
    val shown = TransitModel.filterBrt(stations, q)
    val brt = repo.brt
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        RfCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) { Bold(brt["name"]?.toString() ?: "", 14); Muted("${stations.size} محطة · طول المسار ${T.strOr(brt["lengthKm"])} كم · يومياً 6 ص – 12 م (كل 5–10 د)") }
                }
            Inner {
                Bold("حاسبة مسار وتذكرة الأتوبيس الترددي (BRT)", 12)
                SelectField(stations, from, { from = it }, { "من: $it" })
                SelectField(stations, to, { to = it }, { "إلى: $it" })
                if (solved != null) {
                    if (solved.fare != null) BrandPill("التذكرة: ${ltr("${solved.fare} ج.م")}") else SoftPill("التذكرة: غير مؤكدة رسميًا")
                    Bold("${solved.count} محطة · ~${solved.minutes} دقيقة", 12)
                    if (solved.fare != null) SmallButton("+ سجل التكلفة", { logExpense(store, "ترددي BRT: $from ← $to", solved.fare.toDouble()) })
                }
            }
            T.jmaps(brt["fares"]).forEach { f -> SoftPill("${f.s("label")}: ${f.s("price")}") }
            if (T.truthy(brt["faresNote"])) Muted(brt.s("faresNote"))
            SearchField(q, { q = it }, "ابحث باسم محطة الأتوبيس الترددي (مثال: عدلي منصور، المعادي، المريوطية)...")
        }
        RfCard { shown.forEachIndexed { idx, s ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Body("${idx + 1}. $s", 12, bold = true, modifier = Modifier.weight(1f))
            } } }
        // Item 21 (2026-12-09): BRT stations are bare names with no coordinates — the name-search maps button
        // is gone, like every other name-search in the app. Item 13: no source name here either.
        Muted("التعريفة المسجلة تحتاج مراجعة دورية قبل اعتمادها كسعر حالي.")
    }
}

/** Legacy sub='lrt' and 'monorail'. */
@Composable fun LrtTab(repo: TransitRepo, store: KeyValueStore, initialNet: String) {
    val nets = repo.lrtNetworks
    var net by remember { mutableStateOf(initialNet) }
    fun names(id: String): List<String> = T.jmaps(nets.firstOrNull { it["id"] == id }?.get("stations")).map { it.s("name") }.filter { it.isNotEmpty() }
    var from by remember { mutableStateOf(if (initialNet == "lrt") "عدلي منصور" else names(initialNet).firstOrNull() ?: "") }
    var to by remember { mutableStateOf(if (initialNet == "lrt") "مدينة الفنون والثقافة" else names(initialNet).let { it[minOf(5, it.size - 1)] }) }
    val solved = repo.data.solveLrtOrMonorailRoute(net, from, to)
    val uri = LocalUriHandler.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        RfCard {
            Bold("حاسبة رحلات قطار العاصمة (LRT) والمونوريل", 12)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(nets) { n -> val id = n.s("id")
                TChip(when (id) { "lrt" -> "قطار العاصمة LRT"; "monorail_east" -> "مونوريل شرق النيل"; else -> "مونوريل غرب النيل" }, net == id) { net = id; val l = names(id); from = l.firstOrNull() ?: ""; to = l[minOf(5, l.size - 1)] } } }
            SelectField(names(net), from, { from = it }, { "من: $it" })
            SelectField(names(net), to, { to = it }, { "إلى: $it" })
            if (solved != null) Inner {
                if (solved.fare == null) SoftPill("التعريفة غير معلنة") else BrandPill("التذكرة: ${ltr("${solved.fare} ج.م")}")
                Bold("${solved.count} محطة · ~${solved.minutes} دقيقة", 12)
                if (solved.fare != null) SmallButton("+ سجل التكلفة", { logExpense(store, "${solved.from} ← ${solved.to}", solved.fare.toDouble()) })
            }
        }
        nets.forEach { n -> RfCard {
            val st = T.jmaps(n["stations"])
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) { Bold(HamzaFix.fixHamza(n.s("name")) ?: n.s("name"), 14, modifier = Modifier.weight(1f), maxLines = 2); Spacer(Modifier.width(6.dp)); SoftPill("${st.size} محطة") }
            SoftPill(n.s("fares"))
            if (T.truthy(n["hours"])) Muted(n.s("hours"))
            st.forEach { s -> val has = T.hasCatalogCoordinates(s["lat"], s["lng"])
                if (has) SmallButton("📍 ${HamzaFix.fixHamza(s.s("name")) ?: s.s("name")}", { uri.openUri("https://www.google.com/maps/dir/?api=1&destination=${s.s("lat")},${s.s("lng")}") }) else Body("📍 ${HamzaFix.fixHamza(s.s("name")) ?: s.s("name")}", 12, bold = true) }
        } }
    }
}
