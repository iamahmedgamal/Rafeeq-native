package eg.rafeeq.app.transit.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import eg.rafeeq.app.transit.*
import eg.rafeeq.app.transit.bus.BusBoardHost
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.RfChip
import eg.rafeeq.app.ui.kit.RfDisclosure
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.goldSurface
import eg.rafeeq.app.ui.theme.goldText
import eg.rafeeq.app.ui.theme.selectedBorder
import eg.rafeeq.app.ui.theme.selectedFill
import eg.rafeeq.app.ui.theme.selectedText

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
            Column(Modifier.weight(1f)) { Bold("سوبر جيت", 14); Muted("اختر من وإلى أو ابحث بالشركة") }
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
        // The 22/11 Super Jet sample is gone: a dated sample of one day, printed as if it were the line today, was
        // the emptiest thing on this screen. The live board above it is the real answer.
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

/**
 * The preview's designed band (trains/SuperJet/metro pattern): Nile → teal
 * with the brass dotted route travelling inside it. Internal motion only;
 * the dot moves, the card never does.
 */
@Composable private fun TransitBand(title: String, subtitle: String) {
    val p = LocalRafeeq.current
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(Brush.horizontalGradient(listOf(p.nile, p.brand)))
            .padding(RafeeqSpacing.md),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
            Text(title, color = p.paper, fontWeight = FontWeight.ExtraBold,
                fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title))
            Text(subtitle, color = p.mint,
                fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption))
            PublicRouteDots(dotColor = p.brass, trackColor = p.mint)
        }
    }
}

@Composable private fun PublicRouteDots(modifier: Modifier = Modifier, dotColor: Color, trackColor: Color) {
    val transition = rememberInfiniteTransition(label = "public-route")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "public-route-progress",
    )
    val paper = LocalRafeeq.current.paper
    Canvas(modifier.fillMaxWidth().height(14.dp)) {
        val y = size.height / 2f
        val step = 14.dp.toPx()
        var x = 4.dp.toPx()
        while (x < size.width - 2.dp.toPx()) {
            drawCircle(trackColor, radius = 2.dp.toPx(), center = Offset(x, y))
            x += step
        }
        val dotX = size.width - progress * size.width
        drawCircle(dotColor, radius = 5.dp.toPx(), center = Offset(dotX, y))
        drawCircle(paper, radius = 2.dp.toPx(), center = Offset(dotX, y))
    }
}

/** Drawn swap glyph (two vertical arrows) — trains/SuperJet/metro pattern. */
@Composable private fun PublicSwapGlyph(color: Color) {
    Canvas(Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val stroke = 2.dp.toPx()
        val head = 4.dp.toPx()
        drawLine(color, Offset(w * 0.68f, h * 0.82f), Offset(w * 0.68f, h * 0.18f), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.68f, h * 0.14f), Offset(w * 0.68f - head, h * 0.14f + head), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.68f, h * 0.14f), Offset(w * 0.68f + head, h * 0.14f + head), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.32f, h * 0.18f), Offset(w * 0.32f, h * 0.82f), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.32f, h * 0.86f), Offset(w * 0.32f - head, h * 0.86f - head), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.32f, h * 0.86f), Offset(w * 0.32f + head, h * 0.86f - head), stroke, StrokeCap.Round)
    }
}

/** Gold pill (metro tier-pill pattern) for route numbers / verified fares. */
@Composable private fun GoldPill(text: String) {
    val p = LocalRafeeq.current
    Text(text, Modifier.clip(RoundedCornerShape(50)).background(p.goldSurface)
        .padding(horizontal = RafeeqSpacing.md, vertical = RafeeqSpacing.xs),
        fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
        fontWeight = FontWeight.ExtraBold, color = p.goldText, maxLines = 1)
}

/** Tappable from/to field; chosen state uses the Roles selected* extensions. */
@Composable private fun PlaceField(label: String, value: String, onClick: () -> Unit) {
    val p = LocalRafeeq.current
    val chosen = value.isNotEmpty()
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
            .background(if (chosen) p.selectedFill else paperBg())
            .border(1.dp, if (chosen) p.selectedBorder else lineColor(), RoundedCornerShape(12.dp))
            .clickable(onClick = onClick).padding(RafeeqSpacing.md),
        verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs),
    ) {
        Text(label, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
            color = if (chosen) p.selectedText else mutedColor())
        Text(value.ifEmpty { "اختار مكان" }, fontSize = RafeeqType.body,
            lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.Bold,
            color = if (chosen) p.selectedText else tx())
    }
}

/** Searchable place picker over the catalog's own endpoints and stops. */
@Composable private fun PlacePicker(title: String, places: List<String>, onPick: (String) -> Unit, onClose: () -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    val needle = Catalog.searchKey(q)
    val shown = remember(places, needle) {
        if (needle.isEmpty()) places else places.filter { Catalog.searchKey(it).contains(needle) }
    }
    Dialog(onDismissRequest = onClose) {
        Surface(shape = RoundedCornerShape(16.dp), color = paperBg()) {
            Column(Modifier.padding(RafeeqSpacing.md), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                Bold(title, 14)
                SearchField(q, { q = it }, "ابحث باسم المكان...")
                SmallButton("أي مكان (إلغاء الاختيار)", { onPick("") })
                if (shown.isEmpty()) Muted("مفيش مكان بالاسم ده في خطوط النقل العام المسجلة.")
                LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                    items(shown.take(200)) { place ->
                        Text(place, Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                            .clickable { onPick(place) }.padding(RafeeqSpacing.sm),
                            fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                            fontWeight = FontWeight.Bold, color = tx())
                    }
                }
                if (shown.size > 200) Muted("اكتب أكتر عشان تضيّق النتايج (${shown.size} مكان).")
                SmallButton("إغلاق", onClose)
            }
        }
    }
}

/**
 * Legacy sub='buses' — public transport: minibus + regular buses with
 * route numbers from the bundled catalog. From/to finder over the
 * catalog's own endpoints/stops (exact normalised match, travel order),
 * kind chips, verified-fare gating unchanged. The catalog carries no
 * coordinates, so Maps is a place-name search, never a claimed pin.
 */
@Composable fun BusesTab(repo: TransitRepo) {
    val all = repo.publicBuses
    // No lines loaded = no section: an empty form over a reference paragraph reads as broken, not honest.
    if (all.isEmpty()) return
    var q by rememberSaveable { mutableStateOf("") }
    var kind by rememberSaveable { mutableStateOf(PublicTransitLogic.KIND_ALL) }
    var from by rememberSaveable { mutableStateOf("") }
    var to by rememberSaveable { mutableStateOf("") }
    var picker by rememberSaveable { mutableStateOf<String?>(null) }
    var shownCount by rememberSaveable { mutableStateOf(60) }
    val places = remember(all) { PublicTransitLogic.finderPlaces(all) }
    val idx = remember(all, q, kind, from, to) { PublicTransitLogic.filterPublic(all, q, kind, from, to) }
    val uri = LocalUriHandler.current
    val p = LocalRafeeq.current
    Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md)) {
        RfCard {
            Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                TransitBand("رحلتك بالنقل العام", "ميني باص وأتوبيسات بأرقام خطوطها — اختار هتركب منين وتنزل فين.")
                PlaceField("هتركب من", from) { picker = "from" }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { val t = from; from = to; to = t }, modifier = Modifier.height(48.dp)) {
                        PublicSwapGlyph(color = p.brand)
                        Spacer(Modifier.size(RafeeqSpacing.sm))
                        Text("بدّل المكانين", fontWeight = FontWeight.Bold, fontSize = RafeeqType.body)
                    }
                }
                PlaceField("هتنزل في", to) { picker = "to" }
                LazyRow(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                    items(listOf(
                        PublicTransitLogic.KIND_ALL to "الكل",
                        PublicTransitLogic.KIND_MINIBUS to "ميني باص",
                        PublicTransitLogic.KIND_REGULAR to "أتوبيس عادي",
                    )) { (k, label) -> TChip(label, kind == k) { kind = k; shownCount = 60 } }
                }
                SearchField(q, { q = it; shownCount = 60 }, "ابحث برقم الأتوبيس أو المنطقة...")
                // The line used to read «(505 خط) — المعروض 505» while sixty rows were on screen: a total printed
                // over a list that does not contain it. A number is only stated when it is what the person can
                // count underneath it.
                Muted("بيظهر ${idx.take(shownCount).size} من ${idx.size} خط مطابق لاختيارك. الخطوط مرجعية، والسعر بيظهر بمصدره وتاريخه بس. اتأكد من تشغيل الخط قبل التحرك.")
            }
        }
        if (idx.isEmpty()) RfCard { Muted("مفيش خط مسجل بيعدّي على المكانين دول بالترتيب ده. جرّب مكان واحد بس أو امسح البحث.") }
        idx.take(shownCount).forEach { i -> val b = all[i]
            RfCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    GoldPill(b.s("no").ifEmpty { "خط" })
                    SoftPill(b.s("type").ifEmpty { "نقل جماعي" })
                }
                if (b.s("from").isNotEmpty() || b.s("to").isNotEmpty())
                    Body("${b.s("from")} ← ${b.s("to")}", 12, bold = true)
                Muted(b.s("route"))
                // Dated-source fare policy (Instinct 2026-12-11, legacy
                // fareDisplay): amount prints only with source + date in
                // the same place; never as a confirmed current fare.
                val fareDisplay = FareDisplayLogic.publicFare(b)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    if (fareDisplay.state == FareDisplayLogic.State.VERIFIED) GoldPill(fareDisplay.label)
                    else SoftPill(fareDisplay.label)
                    Row(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                        if (b.s("from").isNotEmpty()) SmallButton("خرائط البداية", { uri.openUri(PublicTransitLogic.mapsSearchUrl(b.s("from"))) })
                        if (b.s("to").isNotEmpty()) SmallButton("خرائط النهاية", { uri.openUri(PublicTransitLogic.mapsSearchUrl(b.s("to"))) })
                    }
                }
                fareDisplay.sourceLine { DateFormat.dmy(it) }.takeIf { it.isNotEmpty() }?.let { Muted(it) }
                if (b.s("fareSourceNote").isNotEmpty()) RfDisclosure("عن المصدر") { Muted(b.s("fareSourceNote")) }
                if (b["contentEdit"] == null && T.truthy(b["sourceDocumentDate"]))
                    EvidenceLine(linkedMapOf<String, Any?>("source" to b["source"], "verifiedAt" to b["sourceDocumentDate"]))
                if (T.truthy(b["note"])) Muted(b.s("note"))
                if (b["contentEdit"] != null) ManualEntryNote(b, "تعديل يدوي غير مؤكد", " المصدر القديم مش تأكيد للمسار الجديد.")
                if (T.truthy(b["unconfirmed"]) && b["contentEdit"] == null) Amber("بيانات الخط غير مؤكدة رسمياً — اتأكد من التشغيل قبل التحرك.")
                if (b["currentOperationConfirmed"] == false) Muted(if (b["contentEdit"] != null) "التشغيل الحالي غير مؤكد، راجع الجهة قبل التحرك." else "مسار في وثيقة مؤرخة، مش تأكيد تشغيل حالي.")
            }
        }
        if (idx.size > shownCount) SmallButton("عرض خطوط أكتر (${idx.size - shownCount} باقي)", { shownCount += 60 })
    }
    // Local val copy before the null check: delegated state cannot smart-cast.
    val openPicker = picker
    if (openPicker != null) {
        PlacePicker(
            title = if (openPicker == "from") "هتركب منين؟" else "هتنزل فين؟",
            places = places,
            onPick = { place -> if (openPicker == "from") from = place else to = place; shownCount = 60; picker = null },
            onClose = { picker = null },
        )
    }
}

/**
 * Microbus + stands directory. Suggest-a-line («افحص خط») is its own section
 * since the 2026-12-11 structure decision; it no longer mounts here.
 *
 * Stands: each stand's departing routes are organised one row per route
 * (destination + Maps), not one joined string. Coordinates pin only where
 * the catalog carries them; otherwise a stand-name search. The hub fare
 * blob prints only with its source + date (FareDisplayLogic) and is never
 * split per route — the data does not map amounts to destinations.
 */
@Composable fun HubsTab(repo: TransitRepo, standsMode: Boolean = true) {
    var city by rememberSaveable { mutableStateOf("الكل") }
    var q by rememberSaveable { mutableStateOf("") }
    var expanded by rememberSaveable { mutableStateOf<ArrayList<String>>(arrayListOf()) }
    val hubs = remember(repo) { repo.microbusHubs.mapIndexed { i, h -> Hubs.normalize(h, i) } }
    val cities = remember(hubs) { PublicTransitLogic.standCities(hubs) }
    val f = hubs.filter { Hubs.matchesCity(it, city) && Hubs.matchesSearch(it, q) }
    val yards = repo.gizaYards
    val uri = LocalUriHandler.current
    Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md)) {
    TransferTips(repo)
    NileBusCard(repo)
    RfCard {
        Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
            if (standsMode) TransitBand("المواقف", "كل موقف والخطوط اللي بتطلع منه، وجهة وجهة.") else TransitBand("الميكروباصات", "خطوط الميكروباص من مواقفها، وجهة وجهة.")
            Muted("دليل المواقف الكبرى والميكروباصات (${f.size} سجل) — سجلات مرجعية قد تتكرر فيها أسماء المواقف، ومش ضمان لتشغيل الخطوط حاليًا. راجع المكان والخط قبل التحرك.")
            SearchField(q, { q = it }, "ابحث باسم الموقف أو الوجهة...")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) { items(cities) { c -> TChip(c, city == c) { city = c } } }
        }
    }
    if (f.isEmpty()) RfCard { Muted("مفيش موقف مسجل بالبحث ده.") }
    f.forEach { h ->
        val routes = PublicTransitLogic.standRoutes(h)
        val key = h.s("uiKey").ifEmpty { h.s("hub") }
        val open = key in expanded
        RfCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Bold(h.s("hub"), 14); SoftPill(h.s("locationLabel"))
            }
            // Dated-source fare policy: only fareConfirmed hubs carry
            // amounts, each with verification source + checked date;
            // withheld amounts never print (FareDisplayLogic.hubFare).
            val hubFare = FareDisplayLogic.hubFare(h)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Muted(if (hubFare.printsAmount) "الأجرة: ${hubFare.label}" else hubFare.label, Modifier.weight(1f))
                if (T.hasCatalogCoordinates(h["lat"], h["lng"]))
                    SmallButton("الاتجاهات ↗", { uri.openUri("https://www.google.com/maps/dir/?api=1&destination=${h.s("lat")},${h.s("lng")}") })
                else if (h.s("hub").isNotEmpty())
                    SmallButton("الموقف على الخرائط", { uri.openUri(PublicTransitLogic.mapsSearchUrl(h.s("hub"))) })
            }
            hubFare.sourceLine { DateFormat.dmy(it) }.takeIf { it.isNotEmpty() }?.let { Muted(it) }
            if (routes.isEmpty()) Muted("الخطوط اللي بتطلع من الموقف ده مش مسجلة عندنا.")
            else {
                SmallButton(if (open) "إخفاء الخطوط ▲" else "الخطوط اللي بتطلع من هنا (${routes.size}) ▼",
                    { expanded = if (open) ArrayList(expanded - key) else ArrayList(expanded + key) })
                if (open) routes.forEach { destination ->
                    Inner {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Body(destination, 12, bold = true, modifier = Modifier.weight(1f))
                            SmallButton("الوجهة على الخرائط", { uri.openUri(PublicTransitLogic.mapsSearchUrl(destination)) })
                        }
                        Muted("الأجرة للوجهة دي مش موثقة عندنا — اسأل في الموقف قبل الركوب.")
                    }
                }
            }
            val ver = h["verification"] as? Map<*, *>
            if (T.truthy(h["unconfirmed"]) && ver?.get("status") != "official") Amber("بيانات الموقف غير مؤكدة رسمياً — اتأكد من تشغيل الخطوط قبل التحرك.")
            if (T.truthy(h["note"])) Muted(h.s("note"))
        }
    }
    // Giza yards/squares (legacy GIZA_YARDS): rendered only when the data
    // export carries them. No coordinates/routes/fares in that dataset —
    // name, address and district only, Maps by name search.
    if (standsMode && yards.isNotEmpty()) {
        RfCard {
            Bold("مواقف وساحات الجيزة (${yards.size})", 14)
            Muted("سجلات مرجعية من محافظة الجيزة، من غير خطوط أو أجرة مسجلة عندنا.")
        }
        yards.forEach { y ->
            RfCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Bold(y.s("name"), 12); SoftPill(y.s("kind"))
                }
                if (y.s("address").isNotEmpty()) Muted(y.s("address"))
                if (y.s("district").isNotEmpty()) Muted(y.s("district"))
                if (y.s("statusText").isNotEmpty()) Amber(y.s("statusText"))
                if (y.s("note").isNotEmpty()) Muted(y.s("note"))
                Row(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                    if (y.s("name").isNotEmpty()) SmallButton("المكان على الخرائط", { uri.openUri(PublicTransitLogic.mapsSearchUrl(y.s("name") + " " + y.s("address"))) })
                }
            }
        }
    }
    }
}
