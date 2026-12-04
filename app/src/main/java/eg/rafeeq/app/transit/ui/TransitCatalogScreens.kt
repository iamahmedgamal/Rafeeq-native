package eg.rafeeq.app.transit.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.transit.*
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.RfChip

private fun JMap.s(k: String) = T.strOr(this[k])
private fun httpsOk(u: String) = u.startsWith("https://")

/** Legacy sub='intercity' (superjet sample and share card are NOT ported yet). */
@Composable fun IntercityTab(repo: TransitRepo, todayCairoIso: String = java.time.LocalDate.now(java.time.ZoneId.of("Africa/Cairo")).toString()) {
    val all = repo.intercity
    val opts = remember(all) { TransitModel.intercityOptions(all) }
    var company by remember { mutableStateOf("الكل") }; var from by remember { mutableStateOf("الكل") }; var to by remember { mutableStateOf("الكل") }; var q by remember { mutableStateOf("") }
    val idx = TransitModel.filterIntercity(all, company, from, to, q)
    val uri = LocalUriHandler.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        RfCard { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Column(Modifier.weight(1f)) { Bold("أتوبيسات السفر بين المحافظات (سوبر جيت)", 14); Muted("اختر من وإلى أو ابحث بالشركة") }
            SoftPill("${idx.size} خط") }
            SelectField(opts.froms, from, { from = it }, { if (it == "الكل") "من: الكل" else "من: $it" })
            SelectField(opts.tos, to, { to = it }, { if (it == "الكل") "إلى: الكل" else "إلى: $it" })
            SelectField(opts.companies, company, { company = it }, { if (it == "الكل") "الشركة: الكل" else it })
            SearchField(q, { q = it }, "ابحث باسم مدينة أو شركة...")
        }
        SuperJetSampleCard(repo, todayCairoIso)
        idx.forEach { i -> val it = all[i]
            RfCard { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Bold(it.s("company"), 14); SoftPill(it.s("badge")) }
                Body(it.s("route"), 12, bold = true)
                val fare = if (T.truthy(it["fareVerifiedAt"])) it.s("fare") else "السعر الحالي غير موثق — راجع موقع الشركة"
                Muted("$fare")
                Muted((if (T.truthy(it["scheduleVerifiedAt"])) "الموعد المسجّل" else "موعد غير مؤكد (اتأكد من الشركة)") + ": " + it.s("schedule").ifEmpty { "راجع الشركة" })
                RoutePrice.routePriceLabel(it).takeIf { l -> l.isNotEmpty() }?.let { l -> Amber(l) }
                if (T.truthy(it["duration"])) Muted(it.s("duration"))
                if (T.truthy(it["unconfirmed"])) Amber("بيانات الخط غير مؤكدة رسمياً — اتأكد من الشركة قبل التحرك.")
                @Suppress("UNCHECKED_CAST") superJetNoteText((repo.extra["SUPERJET_APP_NOTES"] as JMap)[it.s("id")] as? JMap, (repo.extra["SUPERJET_SAMPLE_24"] as JMap)["meta"] as JMap)?.let { t -> Inner { Muted(t) } }
                if (httpsOk(it.s("url"))) SmallButton("موقع الشركة المذكور", { uri.openUri(it.s("url")) }) }
        }
    }
}

/** Legacy sub='buses'. */
@Composable fun BusesTab(repo: TransitRepo) {
    val all = repo.publicBuses; var q by remember { mutableStateOf("") }
    val idx = TransitModel.filterBuses(all, q)
    RfCard {
        Bold("أتوبيسات النقل العام ومواصلات مصر (${all.size} خط)", 14)
        Muted("الخطوط مرجعية، والأجرة غير الموثقة مش هتظهر. اتأكد من تشغيل الخط قبل التحرك.")
        SearchField(q, { q = it }, "ابحث برقم الأتوبيس أو المنطقة...")
        idx.forEach { i -> val b = all[i]
            Inner {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Bold(b.s("no"), 12)
                    val fare = if (!T.truthy(T.trim(T.strOr(b["fare"])))) "السعر غير منشور" else if (T.truthy(b["fareVerifiedAt"])) b.s("fare") else "الأجرة غير موثقة حالياً"
                    SoftPill((b.s("type").ifEmpty { "نقل جماعي" }) + " · " + fare) }
                Muted(b.s("route"))
                if (T.truthy(b["note"])) Muted(b.s("note"))
                if (T.truthy(b["unconfirmed"])) Amber("بيانات الخط غير مؤكدة رسمياً — اتأكد من التشغيل قبل التحرك.")
                if (b["currentOperationConfirmed"] == false) Muted("مسار في وثيقة مؤرخة، مش تأكيد تشغيل حالي.")
            } }
    }
}

/** Legacy sub=community: TransferTips, NileBus, hub guide (CommunityTransit Firestore NOT ported). */
@Composable fun HubsTab(repo: TransitRepo) {
    val cities = listOf("الكل", "القاهرة", "الجيزة", "القليوبية", "الإسكندرية", "القاهرة الجديدة", "الشرقية", "الغربية", "الدقهلية")
    var city by remember { mutableStateOf("الكل") }; var q by remember { mutableStateOf("") }
    val hubs = remember(repo) { repo.microbusHubs.mapIndexed { i, h -> Hubs.normalize(h, i) } }
    val f = hubs.filter { Hubs.matchesCity(it, city) && Hubs.matchesSearch(it, q) }
    val uri = LocalUriHandler.current
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
    TransferTips(repo)
    NileBusCard(repo)
    RfCard {
        Bold("دليل المواقف الكبرى والميكروباصات (${f.size} سجل)", 14)
        Muted("سجلات مرجعية قد تتكرر فيها أسماء المواقف، ومش ضمان لتشغيل الخطوط حاليًا. راجع المكان والخط قبل التحرك.")
        SearchField(q, { q = it }, "ابحث باسم الموقف أو الوجهة...")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(cities) { c -> RfChip(c, city == c) { city = c } } }
        f.forEach { h -> Inner {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Bold(h.s("hub"), 12); SoftPill(h.s("locationLabel")) }
            @Suppress("UNCHECKED_CAST") Muted("الخطوط: " + (h["routes"] as List<String>).joinToString(" · "))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Muted(if (T.truthy(h["fareVerifiedAt"])) "الأجرة: ${h.s("fare")}" else "الأجرة غير موثقة حالياً", Modifier.weight(1f))
                if (T.truthy(h["lat"]) && T.truthy(h["lng"])) SmallButton("الاتجاهات ↗", { uri.openUri("https://www.google.com/maps/dir/?api=1&destination=${h.s("lat")},${h.s("lng")}") })
            }
            val ver = h["verification"] as? Map<*, *>
            if (T.truthy(h["unconfirmed"]) && ver?.get("status") != "official") Amber("بيانات الموقف غير مؤكدة رسمياً — اتأكد من تشغيل الخطوط قبل التحرك.")
            if (T.truthy(h["note"])) Muted(h.s("note"))
        } }
    }
    }
}
