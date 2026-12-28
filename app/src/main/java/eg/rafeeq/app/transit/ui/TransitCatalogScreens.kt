package eg.rafeeq.app.transit.ui

import eg.rafeeq.app.ui.fusion.FusionTokens
import eg.rafeeq.app.i18n.TransitServicesChrome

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import eg.rafeeq.app.transit.*
import eg.rafeeq.app.transit.bus.BusBoardHost
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.RfChip
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.statusBadgeBorder
import eg.rafeeq.app.ui.theme.statusBadgeFill
import eg.rafeeq.app.ui.theme.statusBadgeText
import eg.rafeeq.app.ui.theme.selectedBorder
import eg.rafeeq.app.ui.theme.selectedFill
import eg.rafeeq.app.ui.theme.selectedText
import eg.rafeeq.app.ui.theme.RafeeqRadius

private fun JMap.s(k: String) = T.strOr(this[k])
private fun httpsOk(u: String) = u.startsWith("https://")

/** Legacy sub='intercity': the live bus board first (GoBus / High Jet / SuperJet / BlueBus, direct from the operators), then the Super Jet sample, the directory and the dated price panel. The share card is NOT ported. */
@Composable fun IntercityTab(repo: TransitRepo, todayCairoIso: String = java.time.LocalDate.now(java.time.ZoneId.of("Africa/Cairo")).toString()) {
    val all = repo.intercity
    val opts = remember(all) { TransitModel.intercityOptions(all) }
    var company by rememberSaveable { mutableStateOf("الكل") }; var from by rememberSaveable { mutableStateOf("الكل") }; var to by rememberSaveable { mutableStateOf("الكل") }; var q by rememberSaveable { mutableStateOf("") }
    var catalogueOpen by rememberSaveable { mutableStateOf(false) }
    val idx = TransitModel.filterIntercity(all, company, from, to, q)
    val uri = LocalUriHandler.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // The live board leads the tab (Mewiz, 2026-12-15): it starts from the top, so the two
        // station fields and «اعرض الرحلات» are on screen together when the tab opens, instead of
        // the start-station field sitting above the fold behind the catalogue card.
        BusBoardHost()
        // ONE form on screen: the live board above is the form. The
        // catalogue search used to stack a second from/to/company form
        // directly under it; it now sits behind one 52dp disclosure row.
        RfCard {
            val p = LocalRafeeq.current
            Row(
                Modifier.fillMaxWidth().height(FusionTokens.actionHeight).clip(RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.card))
                    .clickable { catalogueOpen = !catalogueOpen }
                    .padding(horizontal = RafeeqSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(TransitServicesChrome.tr("ابحث في كتالوج الشركات"), fontWeight = FontWeight.Bold, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), modifier = Modifier.weight(1f))
                Text(if (catalogueOpen) "▴" else "▾", color = p.selectedText, fontWeight = FontWeight.Bold, fontSize = RafeeqType.body)
            }
            if (catalogueOpen) {
            // The heading names what this card is and how it differs from the live board above it: Ahmed read the
            // directory as a repeat of the chips («ليه تكرار؟», his video, 25 Dec). It is not a repeat - it is every
            // company's recorded fare and schedule, not today's trips - and now it says so.
            Column(Modifier.fillMaxWidth()) {
                Bold(TransitServicesChrome.tr("دليل الشركات"), 14)
                Muted(TransitServicesChrome.tr("أسعار ومواعيد مسجّلة من كل شركة — مش رحلات النهارده"))
            }
            SelectField(opts.froms, from, { from = it }, { if (it == "الكل") TransitServicesChrome.tr("من: الكل") else TransitServicesChrome.tr("من: {from}", mapOf("from" to (it))) })
            SelectField(opts.tos, to, { to = it }, { if (it == "الكل") TransitServicesChrome.tr("إلى: الكل") else TransitServicesChrome.tr("إلى: {to}", mapOf("to" to (it))) })
            SelectField(opts.companies, company, { company = it }, { if (it == "الكل") TransitServicesChrome.tr("الشركة: الكل") else it })
            SearchField(q, { q = it }, TransitServicesChrome.tr("ابحث باسم مدينة أو شركة..."))
            }
        }
        // The live board now leads the tab (above); the catalogue card, the directory and the
        // dated price panel stay below it as they were.
        // The 22/11 Super Jet sample is gone: a dated sample of one day, printed as if it were the line today, was
        // the emptiest thing on this screen. The live board above it is the real answer.
        // Empty is a state, not a card of muted text (21 Dec): the kit's EmptyState carries it.
        if (catalogueOpen && idx.isEmpty()) eg.rafeeq.app.ui.kit.EmptyState(
            TransitServicesChrome.tr("مفيش شركة مطابقة للبحث ده."),
            TransitServicesChrome.tr("جرّب مدينة أو شركة تانية."),
        )
        if (catalogueOpen) idx.forEach { i -> val it = all[i]
            RfCard { Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Bold(it.s("company"), 14, modifier = Modifier.weight(1f), maxLines = 2); Spacer(Modifier.width(6.dp)); if (it.s("badge").isNotEmpty()) SoftPill(TransitServicesChrome.tr(it.s("badge"))) }
                Body(it.s("route"), 12, bold = true)
                val manualEdit = (it["contentEdit"] as? JMap)?.get("verification") == "unconfirmed"
                if (manualEdit) ManualEntryNote(it, TransitServicesChrome.tr("اتعدّلت يدويًا ولسه ما اتأكدتش"), TransitServicesChrome.tr(" مش تأكيد سعر أو مقاعد أو جدول دائم."))
                if (T.truthy(it["catalogBatch"])) Amber(TransitServicesChrome.tr("نص مسار من استيراد إداري مراجع، مش تأكيد جدول دائم أو سعر أو مقاعد."))
                val fare = if (T.truthy(it["fareVerifiedAt"])) it.s("fare") else TransitServicesChrome.tr("السعر الحالي غير موثق — راجع موقع الشركة")
                Muted("$fare")
                // Instinct 2026-12-09, answer 4: the SOURCE date under the fare, plus our reading date.
                // No structured source date exists for these rows, so it renders «غير مذكور» — never
                // guessed; the reading date is the row's fareVerifiedAt.
                Muted((if (T.truthy(it["scheduleVerifiedAt"])) TransitServicesChrome.tr("الموعد المسجّل") else TransitServicesChrome.tr("موعد من الدليل (اتأكد من الشركة)")) + ": " + it.s("schedule").ifEmpty { TransitServicesChrome.tr("راجع الشركة") })
                RoutePrice.routePriceLabel(it).takeIf { l -> l.isNotEmpty() }?.let { l -> Amber(l) }
                if (T.truthy(it["duration"])) Muted(it.s("duration"))
                if (T.truthy(it["unconfirmed"])) Amber(TransitServicesChrome.tr("بيانات الخط من الدليل — اتأكد من الشركة قبل التحرك."))
                superJetNoteText(T.jmap(repo.extra["SUPERJET_APP_NOTES"])[it.s("id")] as? JMap, T.jmap(T.jmap(repo.extra["SUPERJET_SAMPLE_24"])["meta"]))?.let { t -> Inner { Muted(t) } }
                if (httpsOk(it.s("url"))) SmallButton(TransitServicesChrome.tr("موقع الشركة المذكور"), { uri.openUri(it.s("url")) }) }
        }
        TransportPricesPanel("bus")
    }
}

/** Section header band: solid Nile, title and one line. */
@Composable private fun TransitBand(title: String, subtitle: String) {
    val p = LocalRafeeq.current
    Box(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(RafeeqRadius.control))
            .background(p.nile)
            .padding(horizontal = RafeeqSpacing.sm, vertical = RafeeqSpacing.md),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
            Text(title, color = p.paper, fontWeight = FontWeight.Bold,
                fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title))
            Text(subtitle, color = p.mint,
                fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption))
        }
    }
}


/** Mint status pill for route numbers / verified fares; gold is reserved for the next prayer. */
@Composable private fun GoldPill(text: String) {
    val p = LocalRafeeq.current
    Text(text, Modifier.clip(RoundedCornerShape(50)).background(p.statusBadgeFill).border(1.dp, p.statusBadgeBorder, RoundedCornerShape(50))
        .padding(horizontal = RafeeqSpacing.md, vertical = RafeeqSpacing.sm),
        fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
        fontWeight = FontWeight.Bold, color = p.statusBadgeText, maxLines = 2, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
}

/** Searchable place picker over the catalog's own endpoints and stops. */
@Composable private fun PlacePicker(title: String, places: List<String>, onPick: (String) -> Unit, onClose: () -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    val needle = Catalog.searchKey(q)
    val shown = remember(places, needle) {
        if (needle.isEmpty()) places else places.filter { Catalog.searchKey(it).contains(needle) }
    }
    Dialog(onDismissRequest = onClose) {
        Surface(shape = RoundedCornerShape(RafeeqRadius.row), color = paperBg()) {
            Column(Modifier.padding(horizontal = RafeeqSpacing.sm, vertical = RafeeqSpacing.md), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                Bold(title, 14)
                SearchField(q, { q = it }, TransitServicesChrome.tr("ابحث باسم المكان..."))
                SmallButton(TransitServicesChrome.tr("أي مكان (إلغاء الاختيار)"), { onPick("") })
                if (shown.isEmpty()) eg.rafeeq.app.ui.kit.EmptyState(
                    TransitServicesChrome.tr("مفيش مكان بالاسم ده في خطوط النقل العام المسجلة."),
                )
                LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                    items(shown.take(200)) { place ->
                        Text(place, Modifier.fillMaxWidth().heightIn(min = 48.dp).clip(RoundedCornerShape(RafeeqRadius.small))
                            .clickable { onPick(place) }.padding(RafeeqSpacing.sm)
                            .wrapContentHeight(Alignment.CenterVertically),
                            fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                            fontWeight = FontWeight.Bold, color = tx())
                    }
                }
                if (shown.size > 200) Muted(TransitServicesChrome.tr("اكتب أكتر عشان تضيّق النتائج ({count} مكان).", mapOf("count" to (shown.size))))
                SmallButton(TransitServicesChrome.tr("إغلاق"), onClose)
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
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable fun BusesTab(repo: TransitRepo) {
    val all = repo.publicBuses
    // No lines loaded = no section: an empty form over a reference paragraph reads as broken, not honest.
    if (all.isEmpty()) {
        eg.rafeeq.app.ui.kit.EmptyState(
            TransitServicesChrome.tr("النقل العام مش متاح دلوقتي."),
            TransitServicesChrome.tr("الملف بيتراجع — جرّب تفتح القسم تاني بعد شوية."),
        )
        return
    }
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
                TransitBand(TransitServicesChrome.tr("النقل العام"), TransitServicesChrome.tr("ميني باص وأتوبيسات بأرقام خطوطها."))
                TransitPlaceField(TransitServicesChrome.tr("هتركب من"), from, TransitServicesChrome.tr("اختار مكان")) { picker = "from" }
                // The one swap button (Muse, 2026-12-19): SuperJet/LRT and the bus finder drew their own.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    TransitSwapButton(TransitServicesChrome.tr("بدّل المكانين")) { val t = from; from = to; to = t }
                }
                TransitPlaceField(TransitServicesChrome.tr("هتنزل في"), to, TransitServicesChrome.tr("اختار مكان")) { picker = "to" }
                // FlowRow, not LazyRow: a lazy row inside this scrolling
                // card measured at a clipped height and the card border
                // cut the chips in half (sweep 09-buses). Three chips
                // wrap inside the card instead of being sliced by it.
                androidx.compose.foundation.layout.FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs),
                    verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs),
                ) {
                    listOf(
                        PublicTransitLogic.KIND_ALL to TransitServicesChrome.tr("الكل"),
                        PublicTransitLogic.KIND_MINIBUS to TransitServicesChrome.tr("ميني باص"),
                        PublicTransitLogic.KIND_REGULAR to TransitServicesChrome.tr("أتوبيس عادي"),
                    ).forEach { (k, label) -> TChip(label, kind == k) { kind = k; shownCount = 60 } }
                }
                SearchField(q, { q = it; shownCount = 60 }, TransitServicesChrome.tr("ابحث برقم الأتوبيس أو المنطقة..."))
                // The line used to read «(505 خط) — المعروض 505» while sixty rows were on screen: a total printed
                // over a list that does not contain it. A number is only stated when it is what the person can
                // count underneath it.
                Muted(TransitServicesChrome.tr("بيظهر {shown} من {total} خط. اتأكد من تشغيل الخط قبل التحرك.", mapOf("shown" to (idx.take(shownCount).size), "total" to (idx.size))))
            }
        }
        if (idx.isEmpty()) RfCard { Muted(TransitServicesChrome.tr("مفيش خط مسجل بيعدّي على المكانين دول بالترتيب ده. جرّب مكان واحد بس أو امسح البحث.")) }
        // One fare line above the list (reviewer item 8): the unverified/unpublished sentence is the
        // same for every row that lacks a source, so it printed on all 60 cards and said nothing new
        // 60 times. It is stated once here; a row only carries a pill when it has a real amount.
        // Guarded (21 Dec, crash): `none {}` on an empty list is TRUE, so an empty search fell straight into
        // idx.first() and threw NoSuchElementException — any public-transport search with no matching line
        // took the screen down.
        if (idx.isNotEmpty() && idx.take(shownCount).none { FareDisplayLogic.publicFare(all[it]).state == FareDisplayLogic.State.VERIFIED }) {
            Muted(FareDisplayLogic.publicFare(all[idx.first()]).label)
        }
        idx.take(shownCount).forEach { i -> val b = all[i]
            RfCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    GoldPill(b.s("no").ifEmpty { TransitServicesChrome.tr("خط") })
                    SoftPill(b.s("type").ifEmpty { TransitServicesChrome.tr("نقل جماعي") })
                }
                if (b.s("from").isNotEmpty() || b.s("to").isNotEmpty())
                    Body("${b.s("from")} ${routeArrow()} ${b.s("to")}", 12, bold = true)
                Muted(b.s("route"))
                // Dated-source fare policy (Instinct 2026-12-11, legacy
                // fareDisplay): amount prints only with source + date in
                // the same place; never as a confirmed current fare.
                val fareDisplay = FareDisplayLogic.publicFare(b)
                        androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                    if (fareDisplay.state == FareDisplayLogic.State.VERIFIED) GoldPill(fareDisplay.label)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                        if (b.s("from").isNotEmpty()) SmallButton(TransitServicesChrome.tr("خرائط البداية"), { uri.openUri(PublicTransitLogic.mapsSearchUrl(b.s("from"))) }, Modifier.weight(1f))
                        if (b.s("to").isNotEmpty()) SmallButton(TransitServicesChrome.tr("خرائط النهاية"), { uri.openUri(PublicTransitLogic.mapsSearchUrl(b.s("to"))) }, Modifier.weight(1f))
                    }
                }
                // Ahmed 2026-12-14: fare source/date/note live in «حسابي» > «مصادر المعلومات», not on the card.
                if (T.truthy(b["note"])) Muted(b.s("note"))
                if (b["contentEdit"] != null) ManualEntryNote(b, TransitServicesChrome.tr("تعديل يدوي — راجع الجهة"), "")
                if (T.truthy(b["unconfirmed"]) && b["contentEdit"] == null) Amber(TransitServicesChrome.tr("بيانات الخط من الدليل — اتأكد من التشغيل قبل التحرك."))
                if (b["currentOperationConfirmed"] == false) Muted(if (b["contentEdit"] != null) TransitServicesChrome.tr("راجع الجهة قبل التحرك للتشغيل الحالي.") else TransitServicesChrome.tr("مسار في وثيقة مؤرخة، مش تأكيد تشغيل حالي."))
            }
        }
        if (idx.size > shownCount) SmallButton(TransitServicesChrome.tr("عرض خطوط أكتر (المتبقي: {remaining})", mapOf("remaining" to (idx.size - shownCount))), { shownCount += 60 })
        Spacer(Modifier.height(96.dp))
    }
    // Local val copy before the null check: delegated state cannot smart-cast.
    val openPicker = picker
    if (openPicker != null) {
        PlacePicker(
            title = if (openPicker == "from") TransitServicesChrome.tr("هتركب منين؟") else TransitServicesChrome.tr("هتنزل فين؟"),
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
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable fun HubsTab(repo: TransitRepo, standsMode: Boolean = true) {
    var city by rememberSaveable { mutableStateOf("الكل") }
    var q by rememberSaveable { mutableStateOf("") }
    var expanded by rememberSaveable { mutableStateOf<ArrayList<String>>(arrayListOf()) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // Cairo's stands come from the bundled catalog; the governorate terminals (Greater Cairo + Alexandria) come from
    // the published terminal layers, in the same row shape, so one card, one set of city chips and one search serve
    // both. A row the join could not place simply has no line count (GovernorateTerminals).
    // Parsed on IO, never on Main: the asset is 338 rows and its parse is not a frame's work.
    // Nullable initial value (21 Dec): an empty list meant "loading" and "nothing published" looked the
    // same, so the screen said «no stand recorded» while the file was still being read.
    val governorateState by produceState(initialValue = null as List<JMap>?, ctx) {
        value = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { GovernorateTerminals.load(ctx) }
    }
    val governorateLoading = governorateState == null
    val governorate = governorateState ?: emptyList()
    val hubs = remember(repo, governorate) {
        repo.microbusHubs.mapIndexed { i, h -> Hubs.normalize(h, i) } +
            governorate.mapIndexed { i, h -> Hubs.normalize(h, 1000 + i) }
    }
    val cities = remember(hubs) { PublicTransitLogic.standCities(hubs) }
    val f = hubs.filter { Hubs.matchesCity(it, city) && Hubs.matchesSearch(it, q) }
    val yards = repo.gizaYards
    val uri = LocalUriHandler.current
    Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md)) {
    TransferTips(repo)
    NileBusCard(repo)
    RfCard {
        Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
            if (standsMode) TransitBand(TransitServicesChrome.tr("المواقف"), TransitServicesChrome.tr("كل موقف والخطوط اللي بتطلع منه.")) else TransitBand(TransitServicesChrome.tr("الميكروباصات"), TransitServicesChrome.tr("خطوط الميكروباص من مواقفها."))
            Muted(TransitServicesChrome.tr("المواقف والميكروباصات ({count} سجل). راجع المكان والخط قبل التحرك.", mapOf("count" to (f.size))))
            SearchField(q, { q = it }, TransitServicesChrome.tr("ابحث باسم الموقف أو الوجهة..."))
            // FlowRow, not LazyRow (same fix as the public-transport chips in
            // BusesTab above): a lazy row inside this scrolling card measured
            // at a clipped height and the card border cut the city chips.
            androidx.compose.foundation.layout.FlowRow(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs),
                verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs),
            ) { cities.forEach { c -> TChip(TransitServicesChrome.tr(c), city == c) { city = c } } }
        }
    }
    if (f.isEmpty() && governorateLoading) RfCard {
        eg.rafeeq.app.ui.kit.LoadingState(TransitServicesChrome.tr("بنجهّز المواقف…"))
    } else if (f.isEmpty()) RfCard {
        // An empty governorate is a fact about what has been published, not about transport there. When the
        // data carries the reason, it is printed beside the emptiness (main, 19 Dec) - «صفر هنا معناه مفيش
        // مصدر منشور، مش مفيش مواصلات» - instead of leaving a zero to be read as "there are no buses".
        val absence = if (standsMode) eg.rafeeq.app.transit.GovernorateTerminals.absenceReason(repo.root, city) else null
        if (absence != null) {
            Muted(absence)
        } else {
            Muted(TransitServicesChrome.tr("مفيش موقف مسجل بالبحث ده."))
        }
    }
    f.forEach { h ->
        val routes = PublicTransitLogic.standRoutes(h)
        val key = h.s("uiKey").ifEmpty { h.s("hub") }
        val open = key in expanded
        RfCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Bold(h.s("hub"), 14, modifier = Modifier.weight(1f), maxLines = 2); Spacer(Modifier.width(6.dp)); SoftPill(h.s("locationLabel"))
            }
            // No fare is read at all for a microbus stand (main, 20 Dec: «شيل أي حقل سعر من الميكروباص خالص»).
            // The row below says the fare is undocumented and to ask at the stand — a sentence, never a number, and
            // no `hubFare` lookup that could ever print one.
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Muted(TransitServicesChrome.tr("الأجرة غير موثقة — اسأل في الموقف"), Modifier.weight(1f))
                if (T.hasCatalogCoordinates(h["lat"], h["lng"]))
                    SmallButton(TransitServicesChrome.tr("الاتجاهات ↗"), { uri.openUri("https://www.google.com/maps/dir/?api=1&destination=${h.s("lat")},${h.s("lng")}") })
                else if (h.s("hub").isNotEmpty())
                    SmallButton(TransitServicesChrome.tr("الموقف على الخرائط"), { uri.openUri(PublicTransitLogic.mapsSearchUrl(h.s("hub"))) })
            }
            if (routes.isEmpty()) Muted(TransitServicesChrome.tr("الخطوط اللي بتطلع من الموقف ده مش مسجلة عندنا."))
            else {
                SmallButton(if (open) TransitServicesChrome.tr("إخفاء الخطوط ▲") else TransitServicesChrome.tr("الخطوط اللي بتطلع من هنا ({count}) ▼", mapOf("count" to (routes.size))),
                    { expanded = if (open) ArrayList(expanded - key) else ArrayList(expanded + key) })
                if (open) routes.forEach { destination ->
                    Inner {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Body(destination, 12, bold = true, modifier = Modifier.weight(1f), maxLines = 2)
                            Spacer(Modifier.width(8.dp))
                            SmallButton(TransitServicesChrome.tr("الوجهة على الخرائط"), { uri.openUri(PublicTransitLogic.mapsSearchUrl(destination)) })
                        }
                    }
                }
            }
            val ver = h["verification"] as? Map<*, *>
            if (T.truthy(h["unconfirmed"]) && ver?.get("status") != "official") Amber(TransitServicesChrome.tr("بيانات الموقف من الدليل — اتأكد من تشغيل الخطوط قبل التحرك."))
            if (T.truthy(h["note"])) Muted(h.s("note"))
        }
    }
    // Giza yards/squares (legacy GIZA_YARDS): rendered only when the data
    // export carries them. No coordinates/routes/fares in that dataset —
    // name, address and district only, Maps by name search.
    if (standsMode && yards.isNotEmpty()) {
        RfCard {
            Bold(TransitServicesChrome.tr("مواقف وساحات الجيزة ({count})", mapOf("count" to (yards.size))), 14)
            Muted(TransitServicesChrome.tr("سجلات مرجعية من محافظة الجيزة، من غير خطوط أو أجرة مسجلة عندنا."))
        }
        yards.forEach { y ->
            RfCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Bold(y.s("name"), 12, modifier = Modifier.weight(1f), maxLines = 2); Spacer(Modifier.width(6.dp)); SoftPill(y.s("kind"))
                }
                if (y.s("address").isNotEmpty()) Muted(y.s("address"))
                if (y.s("district").isNotEmpty()) Muted(y.s("district"))
                if (y.s("statusText").isNotEmpty()) Amber(y.s("statusText"))
                if (y.s("note").isNotEmpty()) Muted(y.s("note"))
                Row(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                    if (y.s("name").isNotEmpty()) SmallButton(TransitServicesChrome.tr("المكان على الخرائط"), { uri.openUri(PublicTransitLogic.mapsSearchUrl(y.s("name") + " " + y.s("address"))) })
                }
            }
        }
    }
    }
}
