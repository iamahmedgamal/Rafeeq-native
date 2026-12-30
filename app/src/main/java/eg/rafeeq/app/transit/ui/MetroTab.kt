package eg.rafeeq.app.transit.ui

import eg.rafeeq.app.R
import eg.rafeeq.app.i18n.TransitServicesChrome

import eg.rafeeq.app.share.ShareCards
import eg.rafeeq.app.share.ShareResultButton
import eg.rafeeq.app.ui.fusion.FusionTokens
import eg.rafeeq.app.ui.ltr

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.transit.*
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.cardSurface
import eg.rafeeq.app.ui.theme.dividerLine
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.statusBadgeBorder
import eg.rafeeq.app.ui.theme.statusBadgeFill
import eg.rafeeq.app.ui.theme.statusBadgeText
import eg.rafeeq.app.ui.theme.selectedBorder
import eg.rafeeq.app.ui.theme.selectedFill
import eg.rafeeq.app.ui.theme.selectedText
import eg.rafeeq.app.util.HamzaFix
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.ui.theme.brandText
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.subtleText
import eg.rafeeq.trains.DesignCard
import eg.rafeeq.trains.DesignSwitch
import eg.rafeeq.trains.RunLine
import eg.rafeeq.trains.SheetChip
import eg.rafeeq.trains.TimeEnd
import eg.rafeeq.trains.TrainListNote
import eg.rafeeq.trains.TrainReturnCard
import eg.rafeeq.trains.TrainRouteCard
import eg.rafeeq.trains.TrainsDesignLogic
import eg.rafeeq.trains.designDuration
import eg.rafeeq.app.ui.theme.RafeeqRadius

private const val SAVED_KEY = "rfq_metro_saved"
private const val RECENT_KEY = "rfq_metro_recent"

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable fun MetroTab(repo: TransitRepo, store: KeyValueStore, line4Enabled: Boolean = false) {
    val content = eg.rafeeq.app.datapacks.AppContentStore.current()
    val subscriptions = remember(repo, content) { eg.rafeeq.app.datapacks.AppContentReaders.metroSubscriptions(repo.subscriptions, content) }
    // Line 4 is under construction: never in the solver until it runs (muse, 22 Dec).
    val includeLine4 = false
    var panel by rememberSaveable { mutableStateOf<String?>(null) }
    var paxReg by rememberSaveable { mutableStateOf(1) }; var paxSen by rememberSaveable { mutableStateOf(0) }; var paxDis by rememberSaveable { mutableStateOf(0) }
    var from by rememberSaveable { mutableStateOf("") }; var to by rememberSaveable { mutableStateOf("") }
    var picker by rememberSaveable { mutableStateOf<String?>(null) }
    var mapOpen by rememberSaveable { mutableStateOf(false) }
    var saved by remember { mutableStateOf(TransitModel.loadList(store.get(SAVED_KEY))) }
    val route = remember(repo, from, to, includeLine4) { if (from.isNotEmpty() && to.isNotEmpty() && from != to) repo.data.solveMetroRoute(from, to, includeLine4) else null }
    LaunchedEffect(route) { if (route != null) store.set(RECENT_KEY, MiniJson.write(TransitModel.recordRecent(TransitModel.loadList(store.get(RECENT_KEY)), from, to))) }
    val uri = LocalUriHandler.current
    CompositionLocalProvider(
        LocalLayoutDirection provides androidx.compose.ui.platform.LocalLayoutDirection.current
    ) {
    Column(
        verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md),
    ) {
        val stationsAvailable = repo.metroStations.isNotEmpty()

        if (stationsAvailable) {
            // The card spans the grid's full width with the swap control inside it (muse, 24 Dec). It began in its
            // own centred row under the card (22 Dec), then beside the card (main, 22 Dec), and beside it the row
            // was 28dp off centre for no gain — the fields were symmetric inside the card the whole time.
            // «من فين لفين» بالكتابة (main، ٢٩ ديسمبر ٢٠٢٦، من ملاحظة الوكيل البصري: صفر EditText في الثيم
            // الغامق والفاتح). الكارت اللي تحت بيفتح منتقي محطات بس، فمكانش فيه خانة تتكتب فيها؛ الكارت ده
            // فوقه، ومغيّرش فيه حاجة.
            MetroTypedSearch(
                // The repo hands back station records (name, lat, lng, lines), so the names are read out of them
                // once here: the typed search only ever needs the name a person types.
                stations = remember(repo) {
                    repo.metroStations.mapNotNull { st -> (st["name"] as? String)?.takeIf { it.isNotBlank() } }
                },
                onPickFrom = { from = it },
                onPickTo = { to = it },
            )
            TrainRouteCard(
                fromName = from.ifEmpty {
                    TransitServicesChrome.tr("محطة الركوب")
                },
                toName = to.ifEmpty {
                    TransitServicesChrome.tr("محطة النزول")
                },
                nextLine = if (route != null) {
                    TransitServicesChrome.tr(
                        "مدة تقديرية: {minutes} دقيقة",
                        mapOf("minutes" to route.minutes),
                    )
                } else {
                    TransitServicesChrome.tr(
                        "اختار محطة الركوب والنزول، وهنحسب المسار والأجرة وعدد المحطات."
                    )
                },
                calendarIcon = false,
                // A clock beside the instruction line read as a timetable it does not have; the duration line
                // keeps its clock (main, 25 Dec, ten-shot item 9).
                leadingGlyph = route != null,
                onPickFrom = { picker = "from" },
                onPickTo = { picker = "to" },
                // The section already sits in the scaffold's 16dp, so the card adds none of its own and its edges
                // line up with the section grid above it (main, 22 Dec, list item 6).
                horizontalInset = 0.dp,
                // The swap control sits between the two fields (muse, 24 Dec), inside the card. Beside the card it
                // took 48dp plus its gap off the row, so the card was 344 wide instead of 358 and both fields sat
                // 28dp off the page's centre — while inside the card they were symmetric to the dp all along.
                swapSlot = {
                    TransitSwapButton(TransitServicesChrome.tr("بدّل المحطتين")) {
                        val previousFrom = from
                        from = to
                        to = previousFrom
                    }
                },
            )
        } else {
            TrainListNote(
                TransitServicesChrome.tr(
                    "مفيش محطات مترو محفوظة على الجهاز، فمش هنقدر نحسب مسار من هنا. افتح «خريطة المترو» تحت واختار محطتك منها."
                )
            )
        }

        if (route != null) {
            val review = eg.rafeeq.app.core.rememberReviewMoment()
            RouteSummary(
                route = route,
                repo = repo,
                onExpense = {
                    logExpense(
                        store,
                        TransitServicesChrome.tr(
                            "مترو: {from} ← {to}",
                            mapOf(
                                "from" to from,
                                "to" to to,
                            ),
                        ),
                        route.fare.toDouble(),
                    )
                },
                onSave = {
                    saved = TransitModel.saveTrip(saved, route)
                    store.set(SAVED_KEY, MiniJson.write(saved))
                    // A saved trip is a good moment for the Play rating sheet (rule and quota in ReviewMoment).
                    review()
                },
                uri = { runCatching { uri.openUri(it) } },
            )

            TrainReturnCard(
                fromName = from,
                toName = to,
                onGo = {
                    val previousFrom = from
                    from = to
                    to = previousFrom
                },
            )
        } else if (from.isNotEmpty() && from == to) {
            TrainListNote(
                TransitServicesChrome.tr(
                    "محطة الركوب والنزول نفس المحطة. اختار محطتين مختلفتين."
                )
            )
        } else if (from.isNotEmpty() && to.isNotEmpty()) {
            TrainListNote(
                TransitServicesChrome.tr(
                    "مفيش مسار متاح بين المحطتين في الخريطة المحفوظة."
                )
            )
        }

        // No «خيارات إضافية» box (muse, 22 Dec, through main): its only row was the line-4 switch, and line 4 is
        // not open yet, so the box offered a control that changed nothing a rider can use. The switch is gone with
        // the box and line 4 stays out of the route solver until it runs.

        val defs = listOf(
            // Short enough to fit its half of a 320dp row without an ellipsis (main, 25 Dec, from the 320 frames:
            // «احسب تكلفة مشوارك» was cut to «احسب تكلفة م…», and Ahmed does not accept a clipped label). The
            // card that opens still says what it does, so the shorter chip loses no meaning.
            "calc" to TransitServicesChrome.tr("تكلفة المشوار"),
            "subs" to TransitServicesChrome.tr("باقات المترو"),
            "timeline" to TransitServicesChrome.tr("مسار الخطوط"),
            "map" to TransitServicesChrome.tr("خريطة المترو"),
        )

        Column(
            modifier = Modifier.fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(7.dp),
        ) {
            defs.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    pair.forEach { (key, label) ->
                        SheetChip(
                            text = label,
                            selected = panel == key,
                            modifier = Modifier.weight(1f),
                        ) {
                            panel = if (panel == key) null else key
                        }
                    }
                }
            }
        }
        // «احسب تكلفة مشوارك» with no route chosen used to toggle a panel
        // that never appeared — a dead button. It now says what to do first.
        if (panel == "calc" && route == null) RfCard {
            Bold(TransitServicesChrome.tr("حاسبة تكلفة التذاكر"), 12)
            Muted(TransitServicesChrome.tr("اختار محطة الركوب ومحطة النزول الأول، وهنحسب تكلفة مشوارك حسب عدد الركاب."))
        }
        if (panel == "calc" && route != null) RfCard {
            Bold(TransitServicesChrome.tr("حاسبة تكلفة التذاكر ({from} ← {to})", mapOf("from" to (from), "to" to (to))), 12)
            val tariff = repo.data.evidence.band(route.count)
            val reduced = tariff?.reduced ?: TransitModel.seniorFare(route.fare)
            val accessible = tariff?.accessible ?: 5
            listOf(Triple(TransitServicesChrome.tr("الجمهور"), route.fare, 0), Triple(TransitServicesChrome.tr("كبار السن (60–70 سنة)"), reduced, 1), Triple(TransitServicesChrome.tr("أصحاب الهمم"), accessible, 2)).forEach { (lbl, unit, i) ->
                val v = when (i) { 0 -> paxReg; 1 -> paxSen; else -> paxDis }
                fun set(n: Int) { when (i) { 0 -> paxReg = n; 1 -> paxSen = n; else -> paxDis = n } }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Bold(TransitServicesChrome.tr("{label} ({unit} ج.م)", mapOf("label" to (lbl), "unit" to (unit))), 12, modifier = Modifier.weight(1f), maxLines = 2); Spacer(Modifier.width(6.dp)); Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) { SmallButton("-", { set(maxOf(0, v - 1)) }, modifier = Modifier.semantics { contentDescription = TransitServicesChrome.tr("نقص {label}", mapOf("label" to lbl)) }, enabled = v > 0); Bold("$v", 14); SmallButton("+", { set(minOf(99, v + 1)) }, modifier = Modifier.semantics { contentDescription = TransitServicesChrome.tr("زود {label}", mapOf("label" to lbl)) }, filled = true, enabled = v < 99) } }
            }
            val total = route.fare * paxReg + reduced * paxSen + accessible * paxDis
            // FlowRow, not Row: the long «+ سجل في مصاريف مشاويري» tile
            // squeezed the total into the leftover width; it now wraps
            // under the total when both cannot breathe on one line.
            androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Bold(TransitServicesChrome.tr("الإجمالي: {total} جنيه", mapOf("total" to (total))), 12, maxLines = 2)
                SmallButton(TransitServicesChrome.tr("+ سجل في مصاريف مشاويري"), { logExpense(store, TransitServicesChrome.tr("مترو: {from} ← {to}", mapOf("from" to (from), "to" to (to))), total.toDouble()) }, filled = true) }
        }
        if (panel == "subs") RfCard {
            Bold(TransitServicesChrome.tr("اشتراكات المترو وقطار العاصمة الرسمية (شهري / ربع سنوي / سنوي)"), 12)
            SmallButton(TransitServicesChrome.tr("دليل الاشتراكات PDF ↗"), { uri.openUri("https://files2.mobilitycairo.com/s3fs-public/documents/V2024.05.14%20V1_%20Subscription%20Guide%20.pdf") })
            if (subscriptions.isEmpty()) Muted(TransitServicesChrome.tr("أسعار الباقات مش محفوظة على الجهاز — الأرقام الرسمية في دليل الاشتراكات فوق."))
            subscriptions.forEach { g -> Inner {
                Bold(T.strOr(g["group"]), 12)
                T.jmaps(g["items"]).forEach { it2 ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Body(T.strOr(it2["label"]), 12, modifier = Modifier.weight(1f)); Bold(T.strOr(it2["price"]), 12) }
                    if (T.truthy(it2["note"])) Muted(T.strOr(it2["note"]))
                    (it2["appContentSource"] as? eg.rafeeq.app.datapacks.ContentSource)?.let { eg.rafeeq.app.datapacks.ContentAttribution(it) }
                }
            } }
        }
        if (panel == "timeline") {
            var tl by rememberSaveable { mutableStateOf("line1") }
            RfCard {
                        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { listOf("line1" to TransitServicesChrome.tr("الخط الأول"), "line2" to TransitServicesChrome.tr("الخط الثاني"), "line3" to TransitServicesChrome.tr("الخط الثالث")).forEach { (k, l) -> TChip(l, tl == k) { tl = k } } }
                repo.data.evidence.hours(tl)?.let { hours ->
                    Muted(TransitServicesChrome.tr("أول قطار {first} · نهاية الخدمة {end} · مراجعة {date}",
                        mapOf("first" to hours.first, "end" to hours.end, "date" to hours.checked)))
                }
                val lineStations = repo.metroStations.filter { T.jlist(it["lines"]).contains(tl) }
                if (lineStations.isEmpty()) Muted(TransitServicesChrome.tr("مفيش محطات محفوظة للخط ده على الجهاز — جرّب خط تاني من فوق."))
                lineStations.forEach { s ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Dot(lineColorOf(tl)); Spacer(Modifier.width(8.dp)); Bold(T.strOr(s["name"]), 12, modifier = Modifier.weight(1f), maxLines = 2); if (T.jlist(s["lines"]).size > 1) { Spacer(Modifier.width(6.dp)); SoftPill(TransitServicesChrome.tr("محطة تبادلية")) } } }
            }
        }
        if (panel == "map") RfCard {
            // Muse, 20 Dec: the schematic is the shape (order, interchanges, line colours); the artwork stays as a
            // second view in the same panel, because it shows the real geography that a diagram cannot.
            var mapView by rememberSaveable { mutableStateOf("schematic") }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Same rule inside the map panel: two equal columns, not two chips sized by their labels.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    TChip(TransitServicesChrome.tr("رسم تخطيطي"), mapView == "schematic", modifier = Modifier.weight(1f)) { mapView = "schematic" }
                    TChip(TransitServicesChrome.tr("الصورة"), mapView == "artwork", modifier = Modifier.weight(1f)) { mapView = "artwork" }
                }
                if (mapView == "schematic") {
                    MetroSchematic(repo = repo, includeLine4 = includeLine4)
                } else {
                    MetroMapPreview { mapOpen = true }
                }
            }
        }
        if (saved.isNotEmpty()) RfCard {
            Bold(TransitServicesChrome.tr("مشاويرك المحفوظة:"), 12)
            saved.forEach { t -> Inner(onClick = { from = T.strOr(t["from"]); to = T.strOr(t["to"]) }) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Body(TransitServicesChrome.tr("{from} {arrow} {to} ({fare} ج · {count} {stations})", mapOf("from" to T.strOr(t["from"]), "arrow" to routeArrow(), "to" to T.strOr(t["to"]), "fare" to T.strOr(t["fare"]), "count" to T.strOr(t["count"]), "stations" to TransitServicesChrome.tr(eg.rafeeq.app.i18n.ArabicCount.stations(T.strOr(t["count"]).toIntOrNull() ?: 0)))), 12, bold = true, modifier = Modifier.weight(1f))
                    // No decorative trash icon beside «حذف»: it looked
                    // tappable and did nothing.
                    Spacer(Modifier.width(8.dp))
                    SmallButton(TransitServicesChrome.tr("حذف"), { saved = saved.filter { x -> x["id"] != t["id"] }; store.set(SAVED_KEY, MiniJson.write(saved)) })
                } } }
        }
        // TransitScreen uses ScreenScaffold: let that single scroll owner reserve FAB clearance.
        // A second unconditional spacer here added 96dp before the footer.
        // Polish (2026-12-10): the «التحقق والتفاصيل» disclosure lived here — sources live
        // only in «مصادر المعلومات» in «حسابي», where the metro fares and subscription guide
        // are listed. The freshness warning stays on the transit screen's own footer.
    }
    }
    if (mapOpen) MetroMapDialog(
        repo,
        onPickFrom = { from = it; mapOpen = false },
        onPickTo = { to = it; mapOpen = false },
        onClose = { mapOpen = false },
    )
    picker?.let { which ->
        StationPicker(repo, includeLine4, title = if (which == "from") TransitServicesChrome.tr("اختار محطة الركوب") else TransitServicesChrome.tr("اختار محطة النزول"), onPick = { if (which == "from") from = it else to = it; picker = null }, onClose = { picker = null })
    }
}

@Composable private fun StationPicker(repo: TransitRepo, line4: Boolean, title: String, onPick: (String) -> Unit, onClose: () -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }; var line by rememberSaveable { mutableStateOf("all") }
    val lines = listOf("all" to TransitServicesChrome.tr("الكل"), "line1" to TransitServicesChrome.tr("الخط 1"), "line2" to TransitServicesChrome.tr("الخط 2"), "line3" to TransitServicesChrome.tr("الخط 3")) + if (line4) listOf("line4" to TransitServicesChrome.tr("الخط 4")) else emptyList()
    val needle = foldStationName(T.trim(q))
    val list = repo.metroStations.filter { s -> (line == "all" || T.jlist(s["lines"]).contains(line)) &&
        (needle.isEmpty() || foldStationName(T.strOr(s["name"])).contains(needle) ||
            eg.rafeeq.app.search.SearchAliases.latinName(T.strOr(s["name"])).lowercase().contains(needle)) }
    Dialog(onClose, properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)) {
        // Opaque, full-width sheet: the picker column used to wrap its
        // content inside a default-width dialog, so the page text showed
        // around/through it (Ahmed's video, 2026-12-14). cardSurface is
        // the theme's opaque card colour in both modes; the border
        // separates it from the page behind the scrim.
        val pal = LocalRafeeq.current
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp)
                .clip(RoundedCornerShape(RafeeqRadius.sheet)).background(pal.cardSurface)
                .border(1.dp, pal.dividerLine, RoundedCornerShape(RafeeqRadius.sheet))
                .padding(horizontal = 12.dp, vertical = 16.dp).heightIn(max = 560.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Bold(title, 14, modifier = Modifier.weight(1f), maxLines = 2); Spacer(Modifier.width(6.dp)); SmallButton(TransitServicesChrome.tr("إغلاق"), onClose) }
            SearchField(q, { q = it }, TransitServicesChrome.tr("اكتب اسم المحطة..."))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(lines) { (k, l) -> TChip(l, line == k) { line = k } } }
            // fill = false let the list take only one row's height inside the 560dp sheet, so the picker showed
            // a single station of 39 and looked like it closed (review, 20 Dec).
            LazyColumn(Modifier.weight(1f)) {
                items(list, key = { T.strOr(it["name"]) }) { s -> Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onPick(T.strOr(s["name"])) }.padding(horizontal = 8.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Bold(HamzaFix.fixHamza(T.strOr(s["name"])) ?: T.strOr(s["name"]), 12, modifier = Modifier.weight(1f), maxLines = 2); Spacer(Modifier.width(6.dp)); Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { T.jlist(s["lines"]).forEach { Dot(lineColorOf(it as? String)) } } } }
                if (list.isEmpty()) item { eg.rafeeq.app.ui.kit.EmptyState(TransitServicesChrome.tr("مفيش محطة بالاسم ده."), art = eg.rafeeq.app.ui.kit.EmptyArt.SEARCH) }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
/** The ticket's head: «من» on the start side, «إلى» on the end side, a route mark with the logo's dot between. */
@Composable private fun TicketStations(from: String, to: String) {
    val p = LocalRafeeq.current
    val ink = if (eg.rafeeq.app.ui.theme.LocalIsDark.current) p.brandLight else p.brand
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.Start) {
            Muted(TransitServicesChrome.tr("من محطة"))
            Text(from, fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title), fontWeight = FontWeight.Bold, color = tx(), maxLines = 2)
        }
        val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
        Canvas(Modifier.width(56.dp).height(20.dp)) {
            val y = size.height / 2
            // The Canvas does not mirror: the start dot sits beside «من» on the reading side, the gold one beside «إلى».
            val startX = if (rtl) size.width - 6f else 6f
            val endX = if (rtl) 6f else size.width - 6f
            drawLine(ink.copy(alpha = 0.5f), Offset(8f, y), Offset(size.width - 8f, y), 2.dp.toPx(), StrokeCap.Round,
                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
            drawCircle(ink, 4.dp.toPx(), Offset(startX, y))
            drawCircle(Color(0xFFF4B942), 4.dp.toPx(), Offset(endX, y))
        }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
            Muted(TransitServicesChrome.tr("إلى محطة"))
            Text(to, fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title), fontWeight = FontWeight.Bold, color = tx(), maxLines = 2, textAlign = TextAlign.End)
        }
    }
}

/** The tear line between the ticket's head and its stub. */
@Composable private fun TicketPerforation() {
    val line = mutedColor().copy(alpha = 0.35f)
    Canvas(Modifier.fillMaxWidth().height(10.dp)) {
        val y = size.height / 2
        drawLine(line, Offset(0f, y), Offset(size.width, y), 1.5.dp.toPx(),
            pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())))
    }
}

@Composable private fun RouteSummary(route: MetroRoute, repo: TransitRepo, onExpense: () -> Unit, onSave: () -> Unit, uri: (String) -> Unit) {
    var expanded by rememberSaveable(route.from, route.to) { mutableStateOf(false) }
    val legs = MetroPresentation.legs(route.steps)
    val hasInter = legs.any { it.stations.size > 2 }; val planned = legs.any { it.line == "line4" }
    RfCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Muted(TransitServicesChrome.tr("ملخص مشوارك"), Modifier.weight(1f), maxLines = 2); Spacer(Modifier.width(6.dp)); SoftPill(if (route.interchanges.isNotEmpty()) TransitServicesChrome.tr("{n} تبديل", mapOf("n" to (route.interchanges.size))) else TransitServicesChrome.tr("مباشر بدون تبديل")) }
        val p = LocalRafeeq.current
        // A ticket (Ahmed, 30 Dec 2026: «كارت رحلة شبه التذكرة»): the two stations face each other across the line's
        // route mark, then a perforation, then the stub with fare, time and stations.
        TicketStations(HamzaFix.fixHamza(route.from) ?: route.from, HamzaFix.fixHamza(route.to) ?: route.to)
        TicketPerforation()
        // The three stats sit in their own padded band: bare label/value
        // columns in the card's spaced column had their lower half cut by
        // the next row (video 2026-12-14). Own background + vertical
        // padding + full 1.5x line heights keep every glyph inside.
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.card))
                .background(p.brand.copy(alpha = 0.06f))
                .padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            listOf(TransitServicesChrome.tr("التذكرة المسجلة") to TransitServicesChrome.tr("{fare} ج.م", mapOf("fare" to ltr("${route.fare}"))), TransitServicesChrome.tr("مدة تقديرية") to TransitServicesChrome.tr("{minutes} دقيقة", mapOf("minutes" to (route.minutes))), TransitServicesChrome.tr("محطات المسار") to "${route.count}").forEach { (l, v) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(l, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = mutedColor(), textAlign = TextAlign.Center)
                    Text(v, fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title), fontWeight = FontWeight.Bold, color = tx(), textAlign = TextAlign.Center)
                }
            }
        }
        Text(
            "${TransitServicesChrome.tr(TransitModel.ticketTierName(route.count))} · ${TransitServicesChrome.tr(MetroFare.tierLabel(route.count))}",
            Modifier.clip(RoundedCornerShape(50)).background(p.statusBadgeFill).border(1.dp, p.statusBadgeBorder, RoundedCornerShape(50))
                .padding(horizontal = RafeeqSpacing.sm, vertical = RafeeqSpacing.xs),
            color = p.statusBadgeText,
            fontWeight = FontWeight.Bold,
            fontSize = RafeeqType.caption,
            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
        )
        val bands = listOf(9, 16, 23, 39).mapNotNull { repo.data.evidence.band(it) }
        if (bands.size == 4) {
            Muted(bands.joinToString(" · ") {
                "${it.limit} ${TransitServicesChrome.tr("محطة")} / ${it.regular} ${TransitServicesChrome.tr("ج.م")}"
            })
        } else Muted(TransitServicesChrome.tr(MetroFare.TIERS_LINE))
        // The published tiers are documented for the operator's lines (line 3);
        // lines 1/2 have no operator document, so their fare carries a caution
        // instead of an invented source. Line-3-only routes show tiers as-is.
        if (MetroFare.needsFareCaution(legs.map { it.line })) {
            Muted(TransitServicesChrome.tr("أجرة الخط الأول والتاني محسوبة بنفس شرائح التذاكر المسجلة بالتطبيق، أكّدها من المحطة قبل الركوب."))
        }
        Muted(TransitServicesChrome.tr("التكلفة حسب التعريفة المسجلة بالتطبيق، راجع التعريفة المعلنة بالمحطة. المدة تقريبية ولا تشمل الانتظار. العدد يشمل محطتي الركوب والنزول."))
        if (planned) Amber(TransitServicesChrome.tr("مسار تخطيطي يشمل الخط الرابع قيد التنفيذ، مش رحلة تشغيل حالية على الخط الرابع."))
        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { SmallButton(TransitServicesChrome.tr("حفظ المشوار"), onSave, filled = true); SmallButton(TransitServicesChrome.tr("+ سجل التكلفة"), onExpense) }
        // Share this route as a clean card with the download link.
        ShareResultButton(TransitServicesChrome.tr("شارك المسار"), kind = "metro") {
            ShareCards.metro(
                from = HamzaFix.fixHamza(route.from) ?: route.from,
                to = HamzaFix.fixHamza(route.to) ?: route.to,
                fare = "${route.fare} ج.م",
                stations = "${route.count}",
                minutes = TransitServicesChrome.tr("{minutes} دقيقة", mapOf("minutes" to (route.minutes))),
                note = if (route.interchanges.isNotEmpty())
                    TransitServicesChrome.tr("تبديل في محطة {stations}", mapOf("stations" to (route.interchanges.joinToString(" ثم ") { it.station })))
                else TransitServicesChrome.tr("مسار مباشر على نفس الخط بدون تبديل"),
                english = eg.rafeeq.app.i18n.Strings.lang == "en",
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Bold(TransitServicesChrome.tr("خطوات الرحلة"), 14)
            if (hasInter) SmallButton(if (expanded) TransitServicesChrome.tr("طي المحطات") else TransitServicesChrome.tr("كل المحطات"), { expanded = !expanded })
        }
        legs.forEachIndexed { i, leg ->
            if (i > 0) Amber(TransitServicesChrome.tr("بدّل في {station} إلى {line}", mapOf("station" to (leg.stations.firstOrNull() ?: ""), "line" to TransitServicesChrome.tr(MetroPresentation.LINE_LABEL[leg.line] ?: ""))))
            Inner {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) { Dot(lineColorOf(leg.line)); Bold("${i + 1} · ${TransitServicesChrome.tr(MetroPresentation.LINE_LABEL[leg.line] ?: MetroPresentation.LINE_LABEL["line1"] ?: "")}", 12, modifier = Modifier.weight(1f), maxLines = 2) }; Spacer(Modifier.width(6.dp)); Muted(if (i == 0) TransitServicesChrome.tr("ابدأ من هنا") else TransitServicesChrome.tr("بعد التبديل"), maxLines = 1) }
                leg.stations.forEachIndexed { si, name ->
                    val edge = si == 0 || si == leg.stations.size - 1
                    if (!expanded && !edge) { if (si == 1) Muted(TransitServicesChrome.tr("{n} محطات بينية", mapOf("n" to (leg.stations.size - 2)))) }
                    else Body(HamzaFix.fixHamza(name) ?: name, 12, bold = edge)
                }
            }
        }
        listOf(TransitServicesChrome.tr("اتجاه محطة الركوب") to route.from, TransitServicesChrome.tr("اتجاه محطة النزول") to route.to).forEach { (l, n) ->
            repo.metroStations.firstOrNull { it["name"] == n }?.let { s -> if (T.hasCatalogCoordinates(s["lat"], s["lng"])) SmallButton(l, { uri("https://www.google.com/maps/dir/?api=1&destination=${s["lat"]},${s["lng"]}") }) }
        }
    }
}

/** How many station suggestions one typed field shows: enough to pick from, few enough to keep the card short. */
private const val METRO_SUGGESTION_ROWS = 6

/**
 * The typed search the person asked for: «من فين» and «لفين» as two fields over the metro's own station list,
 * with suggestions under each. Picking a suggestion fills the same `from`/`to` the picker fills, so the route,
 * the fare and the station count below it work exactly as they did.
 */
@Composable
private fun MetroTypedSearch(
    stations: List<String>,
    onPickFrom: (String) -> Unit,
    onPickTo: (String) -> Unit,
) {
    val p = LocalRafeeq.current
    var fromQuery by rememberSaveable { mutableStateOf("") }
    var toQuery by rememberSaveable { mutableStateOf("") }
    // 0 = no list open, 1 = the «من فين» list, 2 = the «لفين» list.
    var openList by rememberSaveable { mutableStateOf(0) }
    val fromMatches = remember(fromQuery, stations) { metroStationMatches(stations, fromQuery) }
    val toMatches = remember(toQuery, stations) { metroStationMatches(stations, toQuery) }

    Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
        Text(
            TransitServicesChrome.tr("من فين لفين"),
            color = p.ink,
            fontWeight = FontWeight.Bold,
            fontSize = RafeeqType.title,
            lineHeight = RafeeqType.lineHeight(RafeeqType.title),
        )
        androidx.compose.material3.OutlinedTextField(
            value = fromQuery,
            onValueChange = { fromQuery = it; openList = 1 },
            label = { Text(TransitServicesChrome.tr("من فين؟"), fontSize = RafeeqType.label) },
            placeholder = { Text(TransitServicesChrome.tr("اكتب اسم المحطة"), fontSize = RafeeqType.body) },
            singleLine = true,
            colors = eg.rafeeq.app.ui.kit.rfFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        if (openList == 1 && fromQuery.isNotBlank()) {
            MetroStationSuggestions(fromMatches) { onPickFrom(it); fromQuery = it; openList = 0 }
        }
        androidx.compose.material3.OutlinedTextField(
            value = toQuery,
            onValueChange = { toQuery = it; openList = 2 },
            label = { Text(TransitServicesChrome.tr("لفين؟"), fontSize = RafeeqType.label) },
            placeholder = { Text(TransitServicesChrome.tr("اكتب اسم المحطة"), fontSize = RafeeqType.body) },
            singleLine = true,
            colors = eg.rafeeq.app.ui.kit.rfFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        if (openList == 2 && toQuery.isNotBlank()) {
            MetroStationSuggestions(toMatches) { onPickTo(it); toQuery = it; openList = 0 }
        }
    }
}

/** Substring match on the station name. An empty query offers nothing: a list of 60 stations is not a suggestion. */
private fun metroStationMatches(stations: List<String>, query: String): List<String> {
    val q = query.trim()
    if (q.isEmpty()) return emptyList()
    return stations.filter { it.contains(q) }.take(METRO_SUGGESTION_ROWS)
}

/** The rows under a typed field. «No station by that name» is said out loud, not shown as an empty gap. */
@Composable
private fun MetroStationSuggestions(matches: List<String>, onPick: (String) -> Unit) {
    val p = LocalRafeeq.current
    if (matches.isEmpty()) {
        Text(
            TransitServicesChrome.tr("مفيش محطة بالاسم ده."),
            color = p.mutedText,
            fontSize = RafeeqType.label,
            lineHeight = RafeeqType.lineHeight(RafeeqType.label),
        )
        return
    }
    Column(Modifier.fillMaxWidth()) {
        matches.forEach { name ->
            Text(
                name,
                color = p.ink,
                fontSize = RafeeqType.body,
                lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 44.dp)
                    .clip(RoundedCornerShape(RafeeqRadius.control))
                    .clickable { onPick(name) }
                    .padding(horizontal = RafeeqSpacing.sm, vertical = RafeeqSpacing.xs),
            )
        }
    }
}
