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
import eg.rafeeq.app.transit.bus.BusBoardHost
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.RfChip
import eg.rafeeq.app.ui.kit.RfDisclosure

private fun JMap.s(k: String) = T.strOr(this[k])
private fun httpsOk(u: String) = u.startsWith("https://")

/** Legacy sub='intercity': the live bus board first (GoBus / High Jet / SuperJet / BlueBus, direct from the operators), then the Super Jet sample, the directory and the dated price panel. The share card is NOT ported. */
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
        // Live intercity board (bus module): direct reads from GoBus, High Jet, SuperJet and BlueBus,
        // plus honest handoff cards for White Bus and the public-sector companies. The sample card,
        // the directory and the dated price panel below stay as they were.
        BusBoardHost()
        SuperJetSampleCard(repo, todayCairoIso)
        idx.forEach { i -> val it = all[i]
            RfCard { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Bold(it.s("company"), 14); SoftPill(it.s("badge")) }
                Body(it.s("route"), 12, bold = true)
                val manualEdit = (it["contentEdit"] as? JMap)?.get("verification") == "unconfirmed"
                if (manualEdit) ManualEntryNote(it, "اتعدّلت يدويًا ولسه ما اتأكدتش", " مش تأكيد سعر أو مقاعد أو جدول دائم.")
                else EvidenceLine(it)
                if (T.truthy(it["catalogBatch"])) Amber("نص مسار من استيراد إداري مراجع، مش تأكيد جدول دائم أو سعر أو مقاعد.")
                val fare = if (T.truthy(it["fareVerifiedAt"])) it.s("fare") else "السعر الحالي غير موثق — راجع موقع الشركة"
                Muted("$fare")
                // Instinct 2026-12-09, answer 4: the SOURCE date under the fare, plus our reading date.
                // No structured source date exists for these rows, so it renders «غير مذكور» — never
                // guessed; the reading date is the row's fareVerifiedAt.
                if (T.truthy(it["fareVerifiedAt"])) Muted("تاريخ المصدر: غير مذكور · اتقرا يوم " + DateFormat.dmy(it.s("fareVerifiedAt")))
                Muted((if (T.truthy(it["scheduleVerifiedAt"])) "الموعد المسجّل" else "موعد غير مؤكد (اتأكد من الشركة)") + ": " + it.s("schedule").ifEmpty { "راجع الشركة" })
                RoutePrice.routePriceLabel(it).takeIf { l -> l.isNotEmpty() }?.let { l -> Amber(l); Muted("تاريخ المصدر: غير مذكور · اتقرا يوم " + DateFormat.dmy(it.s("priceFetchedAt"))) }
                if (T.truthy(it["duration"])) Muted(it.s("duration"))
                if (T.truthy(it["unconfirmed"])) Amber("بيانات الخط غير مؤكدة رسمياً — اتأكد من الشركة قبل التحرك.")
                @Suppress("UNCHECKED_CAST") superJetNoteText((repo.extra["SUPERJET_APP_NOTES"] as JMap)[it.s("id")] as? JMap, (repo.extra["SUPERJET_SAMPLE_24"] as JMap)["meta"] as JMap)?.let { t -> Inner { Muted(t) } }
                if (httpsOk(it.s("url"))) SmallButton("موقع الشركة المذكور", { uri.openUri(it.s("url")) }) }
        }
        TransportPricesPanel("bus")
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
                // Instinct 2026-12-09, answer 4: the SOURCE date under the fare, plus our reading date
                // (the row's fareVerifiedAt). No structured source date exists, so «غير مذكور».
                if (T.truthy(b["fareVerifiedAt"]) && T.truthy(T.trim(T.strOr(b["fare"])))) Muted("تاريخ المصدر: غير مذكور · اتقرا يوم " + DateFormat.dmy(b.s("fareVerifiedAt")))
                Muted(b.s("route"))
                if (b["contentEdit"] == null && T.truthy(b["sourceDocumentDate"]))
                    EvidenceLine(linkedMapOf<String, Any?>("source" to b["source"], "verifiedAt" to b["sourceDocumentDate"]))
                // Item 13 (2026-12-09): the fare's source note is gone — sources live only in
                // «مصادر المعلومات». The verification state of the fare itself stays on the line above.
                if (T.truthy(b["note"])) Muted(b.s("note"))
                if (b["contentEdit"] != null) ManualEntryNote(b, "تعديل يدوي غير مؤكد", " المصدر القديم مش تأكيد للمسار الجديد.")
                if (T.truthy(b["unconfirmed"]) && b["contentEdit"] == null) Amber("بيانات الخط غير مؤكدة رسمياً — اتأكد من التشغيل قبل التحرك.")
                if (b["currentOperationConfirmed"] == false) Muted(if (b["contentEdit"] != null) "التشغيل الحالي غير مؤكد، راجع الجهة قبل التحرك." else "مسار في وثيقة مؤرخة، مش تأكيد تشغيل حالي.")
            } }
    }
}

/**
 * Legacy sub=community: CommunityTransit, then TransferTips, the Nile bus card and the hub guide.
 * CommunityTransit mounts only when the shell passes a repository it can read and write through; with no
 * repository the tab is the directory alone, rather than a card with an add button that cannot save.
 */
@Composable fun HubsTab(repo: TransitRepo, community: TransitCommunityRepository? = null) {
    val cities = listOf("الكل", "القاهرة", "الجيزة", "القليوبية", "الإسكندرية", "القاهرة الجديدة", "الشرقية", "الغربية", "الدقهلية")
    var city by remember { mutableStateOf("الكل") }; var q by remember { mutableStateOf("") }
    val hubs = remember(repo) { repo.microbusHubs.mapIndexed { i, h -> Hubs.normalize(h, i) } }
    val f = hubs.filter { Hubs.matchesCity(it, city) && Hubs.matchesSearch(it, q) }
    val uri = LocalUriHandler.current
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
    if (community != null) CommunityTransitCard(repo, community)
    TransferTips(repo)
    NileBusCard(repo)
    RfCard {
        Bold("دليل المواقف الكبرى والميكروباصات (${f.size} سجل)", 14)
        Muted("سجلات مرجعية قد تتكرر فيها أسماء المواقف، ومش ضمان لتشغيل الخطوط حاليًا. راجع المكان والخط قبل التحرك.")
        SearchField(q, { q = it }, "ابحث باسم الموقف أو الوجهة...")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(cities) { c -> TChip(c, city == c) { city = c } } }
        f.forEach { h -> Inner {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Bold(h.s("hub"), 12); SoftPill(h.s("locationLabel")) }
            @Suppress("UNCHECKED_CAST") Muted("الخطوط: " + (h["routes"] as List<String>).joinToString(" · "))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Muted(if (T.truthy(h["fareVerifiedAt"])) "الأجرة: ${h.s("fare")}" else "الأجرة غير موثقة حالياً", Modifier.weight(1f))
                if (T.hasCatalogCoordinates(h["lat"], h["lng"])) SmallButton("الاتجاهات ↗", { uri.openUri("https://www.google.com/maps/dir/?api=1&destination=${h.s("lat")},${h.s("lng")}") })
            }
            // Instinct 2026-12-09, answer 4: the SOURCE date under the fare, plus our reading date
            // (the row's fareVerifiedAt). No structured source date exists, so «غير مذكور».
            if (T.truthy(h["fareVerifiedAt"])) Muted("تاريخ المصدر: غير مذكور · اتقرا يوم " + DateFormat.dmy(h.s("fareVerifiedAt")))
            val ver = h["verification"] as? Map<*, *>
            if (T.truthy(h["unconfirmed"]) && ver?.get("status") != "official") Amber("بيانات الموقف غير مؤكدة رسمياً — اتأكد من تشغيل الخطوط قبل التحرك.")
            if (T.truthy(h["note"])) Muted(h.s("note"))
        } }
    }
    }
}
