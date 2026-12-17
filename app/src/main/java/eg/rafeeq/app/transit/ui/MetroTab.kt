package eg.rafeeq.app.transit.ui

import eg.rafeeq.app.i18n.TransitServicesChrome

import eg.rafeeq.app.share.ShareCards
import eg.rafeeq.app.share.ShareResultButton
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

private const val SAVED_KEY = "rfq_metro_saved"
private const val RECENT_KEY = "rfq_metro_recent"

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable fun MetroTab(repo: TransitRepo, store: KeyValueStore, line4Enabled: Boolean = false) {
    var includeLine4 by rememberSaveable { mutableStateOf(line4Enabled) }
    var panel by rememberSaveable { mutableStateOf<String?>(null) }
    var paxReg by rememberSaveable { mutableStateOf(1) }; var paxSen by rememberSaveable { mutableStateOf(0) }; var paxDis by rememberSaveable { mutableStateOf(0) }
    var options by rememberSaveable { mutableStateOf(false) }
    var from by rememberSaveable { mutableStateOf("") }; var to by rememberSaveable { mutableStateOf("") }
    var picker by rememberSaveable { mutableStateOf<String?>(null) }
    var mapOpen by rememberSaveable { mutableStateOf(false) }
    var saved by remember { mutableStateOf(TransitModel.loadList(store.get(SAVED_KEY))) }
    val route = remember(from, to, includeLine4) { if (from.isNotEmpty() && to.isNotEmpty() && from != to) repo.data.solveMetroRoute(from, to, includeLine4) else null }
    LaunchedEffect(route) { if (route != null) store.set(RECENT_KEY, MiniJson.write(TransitModel.recordRecent(TransitModel.loadList(store.get(RECENT_KEY)), from, to))) }
    val uri = LocalUriHandler.current
    Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md)) {
        RfCard {
            Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                // Solid Nile band, same as the other transit sections. No gradient,
                // no dotted decoration: the title and one line are the whole header.
                val p = LocalRafeeq.current
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(p.nile)
                        .padding(horizontal = RafeeqSpacing.sm, vertical = RafeeqSpacing.md),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                        Text(
                            TransitServicesChrome.tr("المترو"),
                            color = p.paper,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = RafeeqType.title,
                            lineHeight = RafeeqType.lineHeight(RafeeqType.title),
                        )
                        Text(
                            TransitServicesChrome.tr("اختار محطة الركوب والنزول، وهنحسب المسار والأجرة وعدد المحطات."),
                            color = p.mint,
                            fontSize = RafeeqType.caption,
                            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                        )
                    }
                }
                // Item 4: the station list is empty in this build, so the two pickers were two empty boxes asking to
                // be pressed and answering with nothing. They leave the screen until there are stations to choose.
                if (repo.metroStations.isEmpty()) {
                    Muted(TransitServicesChrome.tr("محطات المترو مش متاحة في النسخة دي لسه، فاختيار المحطة مش ظاهر. المسار والأجرة هيشتغلوا أول ما المحطات تتضاف."))
                } else {
                StationButton(TransitServicesChrome.tr("محطة الركوب"), from) { picker = "from" }
                // Independent round swap between the fields, same pattern
                // as SuperJet: a text row read as a third field action.
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    Box(
                        Modifier.size(48.dp).clip(RoundedCornerShape(999.dp))
                            .background(p.selectedFill)
                            .border(1.dp, p.selectedBorder, RoundedCornerShape(999.dp))
                            .clickable { val t = from; from = to; to = t }
                            .semantics { contentDescription = TransitServicesChrome.tr("بدّل المحطتين") },
                        contentAlignment = Alignment.Center,
                    ) { SwapGlyph(color = p.selectedText) }
                }
                StationButton(TransitServicesChrome.tr("محطة النزول"), to) { picker = "to" }
                }
            }
        }
        if (route != null) RouteSummary(route, repo, onExpense = { logExpense(store, TransitServicesChrome.tr("مترو: {from} ← {to}", mapOf("from" to (from), "to" to (to))), route.fare.toDouble()) }, onSave = { saved = TransitModel.saveTrip(saved, route); store.set(SAVED_KEY, MiniJson.write(saved)) }, uri = { uri.openUri(it) })
        if (route == null && from.isNotEmpty() && from == to) Muted(TransitServicesChrome.tr("محطة الركوب والنزول نفس المحطة. اختار محطتين مختلفتين."))
        RfCard {
            // Full-width 52dp disclosure row: a small button left most of
            // the card dead and did not read as expanding the card.
            Row(
                Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(14.dp))
                    .clickable { options = !options }
                    .padding(horizontal = RafeeqSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(TransitServicesChrome.tr("خيارات إضافية"), fontWeight = FontWeight.Bold, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), modifier = Modifier.weight(1f))
                Text(if (options) "▴" else "▾", fontWeight = FontWeight.Bold, fontSize = RafeeqType.body)
            }
            if (options) Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = includeLine4, role = Role.Checkbox) { includeLine4 = it }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.Checkbox(includeLine4, null); Body(TransitServicesChrome.tr("تضمين محطات الخط الرابع (قيد التنفيذ: حدائق الأشجار - الهرم - الفسطاط)"), modifier = Modifier.weight(1f))
            }
        }
        androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("calc" to TransitServicesChrome.tr("احسب تكلفة مشوارك"), "subs" to TransitServicesChrome.tr("باقات المترو"), "timeline" to TransitServicesChrome.tr("مسار الخطوط"), "map" to TransitServicesChrome.tr("خريطة المترو")).forEach { (k, l) -> TChip(l, panel == k) { panel = if (panel == k) null else k } }
        }
        // «احسب تكلفة مشوارك» with no route chosen used to toggle a panel
        // that never appeared — a dead button. It now says what to do first.
        if (panel == "calc" && route == null) RfCard {
            Bold(TransitServicesChrome.tr("حاسبة تكلفة التذاكر"), 12)
            Muted(TransitServicesChrome.tr("اختار محطة الركوب ومحطة النزول الأول، وهنحسب تكلفة مشوارك حسب عدد الركاب."))
        }
        if (panel == "calc" && route != null) RfCard {
            Bold(TransitServicesChrome.tr("حاسبة تكلفة التذاكر ({from} ← {to})", mapOf("from" to (from), "to" to (to))), 12)
            listOf(Triple(TransitServicesChrome.tr("الجمهور"), route.fare, 0), Triple(TransitServicesChrome.tr("كبار السن (60–70 سنة)"), TransitModel.seniorFare(route.fare), 1), Triple(TransitServicesChrome.tr("أصحاب الهمم"), 5, 2)).forEach { (lbl, unit, i) ->
                val v = when (i) { 0 -> paxReg; 1 -> paxSen; else -> paxDis }
                fun set(n: Int) { when (i) { 0 -> paxReg = n; 1 -> paxSen = n; else -> paxDis = n } }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Bold(TransitServicesChrome.tr("{label} ({unit} ج)", mapOf("label" to (lbl), "unit" to (unit))), 12, modifier = Modifier.weight(1f), maxLines = 2); Spacer(Modifier.width(6.dp)); Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { SmallButton("-", { set(maxOf(0, v - 1)) }, modifier = Modifier.semantics { contentDescription = TransitServicesChrome.tr("نقص {label}", mapOf("label" to lbl)) }, enabled = v > 0); Bold("$v", 14); SmallButton("+", { set(minOf(99, v + 1)) }, modifier = Modifier.semantics { contentDescription = TransitServicesChrome.tr("زود {label}", mapOf("label" to lbl)) }, filled = true, enabled = v < 99) } }
            }
            val total = TransitModel.calcTotal(route.fare, paxReg, paxSen, paxDis)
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
            if (repo.subscriptions.isEmpty()) Muted(TransitServicesChrome.tr("باقات المترو مش متاحة في النسخة دي لسه."))
            repo.subscriptions.forEach { g -> Inner {
                Bold(T.strOr(g["group"]), 12)
                T.jmaps(g["items"]).forEach { it2 ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Body(T.strOr(it2["label"]), 12, modifier = Modifier.weight(1f)); Bold(T.strOr(it2["price"]), 12) }
                    if (T.truthy(it2["note"])) Muted(T.strOr(it2["note"]))
                }
            } }
        }
        if (panel == "timeline") {
            var tl by rememberSaveable { mutableStateOf("line1") }
            RfCard {
                        androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) { listOf("line1" to TransitServicesChrome.tr("الخط الأول"), "line2" to TransitServicesChrome.tr("الخط الثاني"), "line3" to TransitServicesChrome.tr("الخط الثالث")).forEach { (k, l) -> TChip(l, tl == k) { tl = k } } }
                val lineStations = repo.metroStations.filter { T.jlist(it["lines"]).contains(tl) }
                if (lineStations.isEmpty()) Muted(TransitServicesChrome.tr("محطات الخط ده مش متاحة في النسخة دي لسه."))
                lineStations.forEach { s ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Dot(lineColorOf(tl)); Spacer(Modifier.width(8.dp)); Bold(T.strOr(s["name"]), 12, modifier = Modifier.weight(1f), maxLines = 2); if (T.jlist(s["lines"]).size > 1) { Spacer(Modifier.width(6.dp)); SoftPill(TransitServicesChrome.tr("محطة تبادلية")) } } }
            }
        }
        if (panel == "map") RfCard { MetroMapPreview { mapOpen = true } }
        if (saved.isNotEmpty()) RfCard {
            Bold(TransitServicesChrome.tr("مشاويرك المحفوظة:"), 12)
            saved.forEach { t -> Inner(onClick = { from = T.strOr(t["from"]); to = T.strOr(t["to"]) }) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Body(TransitServicesChrome.tr("{from} {arrow} {to} ({fare} ج · {count} محطة)", mapOf("from" to T.strOr(t["from"]), "arrow" to routeArrow(), "to" to T.strOr(t["to"]), "fare" to T.strOr(t["fare"]), "count" to T.strOr(t["count"]))), 12, bold = true, modifier = Modifier.weight(1f))
                    // No decorative trash icon beside «حذف»: it looked
                    // tappable and did nothing.
                    Spacer(Modifier.width(6.dp))
                    SmallButton(TransitServicesChrome.tr("حذف"), { saved = saved.filter { x -> x["id"] != t["id"] }; store.set(SAVED_KEY, MiniJson.write(saved)) })
                } } }
        }
        // 96dp bottom clearance: last result rows scroll clear of the
        // floating R and the tab bar instead of ending under them.
        Spacer(Modifier.height(96.dp))
        // Polish (2026-12-10): the «التحقق والتفاصيل» disclosure lived here — sources live
        // only in «مصادر المعلومات» in «حسابي», where the metro fares and subscription guide
        // are listed. The freshness warning stays on the transit screen's own footer.
    }
    if (mapOpen) MetroMapDialog(
        repo,
        onPickFrom = { from = it; mapOpen = false },
        onPickTo = { to = it; mapOpen = false },
        onClose = { mapOpen = false },
    )
    picker?.let { which ->
        StationPicker(repo, includeLine4, title = if (which == "from") TransitServicesChrome.tr("اختر محطة الركوب") else TransitServicesChrome.tr("اختر محطة النزول"), onPick = { if (which == "from") from = it else to = it; picker = null }, onClose = { picker = null })
    }
}

@Composable private fun StationButton(label: String, value: String, onClick: () -> Unit) {
    val p = LocalRafeeq.current
    val chosen = value.isNotEmpty()
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(if (chosen) p.selectedFill else paperBg())
            .border(1.dp, if (chosen) p.selectedBorder else lineColor(), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick).padding(horizontal = RafeeqSpacing.sm, vertical = RafeeqSpacing.md),
    ) {
        Text(
            label,
            color = if (chosen) p.selectedText else mutedColor(),
            fontSize = RafeeqType.caption,
            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
        )
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                value.ifEmpty { TransitServicesChrome.tr("اختر محطة") },
                color = tx(),
                fontWeight = FontWeight.ExtraBold,
                fontSize = RafeeqType.body,
                lineHeight = RafeeqType.lineHeight(RafeeqType.body),
                maxLines = 2, overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
            // Selection chevron: the field opens a picker and says so.
            Text("▾", color = if (chosen) p.selectedText else mutedColor(), fontWeight = FontWeight.Bold, fontSize = RafeeqType.body)
        }
    }
}


/** Drawn swap glyph (two vertical arrows) — no text-as-icon, no new drawable. */
@Composable
private fun SwapGlyph(color: Color) {
    Canvas(Modifier.size(20.dp)) {
        val w = size.width
        val h = size.height
        val stroke = 2.dp.toPx()
        val head = 4.dp.toPx()
        // Up arrow on the right, down arrow on the left.
        drawLine(color, Offset(w * 0.68f, h * 0.82f), Offset(w * 0.68f, h * 0.18f), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.68f, h * 0.14f), Offset(w * 0.68f - head, h * 0.14f + head), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.68f, h * 0.14f), Offset(w * 0.68f + head, h * 0.14f + head), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.32f, h * 0.18f), Offset(w * 0.32f, h * 0.82f), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.32f, h * 0.86f), Offset(w * 0.32f - head, h * 0.86f - head), stroke, StrokeCap.Round)
        drawLine(color, Offset(w * 0.32f, h * 0.86f), Offset(w * 0.32f + head, h * 0.86f - head), stroke, StrokeCap.Round)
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
                .clip(RoundedCornerShape(24.dp)).background(pal.cardSurface)
                .border(1.dp, pal.dividerLine, RoundedCornerShape(24.dp))
                .padding(horizontal = 12.dp, vertical = 16.dp).heightIn(max = 560.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Bold(title, 14, modifier = Modifier.weight(1f), maxLines = 2); Spacer(Modifier.width(6.dp)); SmallButton(TransitServicesChrome.tr("إغلاق"), onClose) }
            SearchField(q, { q = it }, TransitServicesChrome.tr("اكتب اسم المحطة..."))
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(lines) { (k, l) -> TChip(l, line == k) { line = k } } }
            LazyColumn(Modifier.weight(1f, fill = false)) {
                items(list, key = { T.strOr(it["name"]) }) { s -> Row(Modifier.fillMaxWidth().heightIn(min = 48.dp).clickable { onPick(T.strOr(s["name"])) }.padding(horizontal = 8.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Bold(HamzaFix.fixHamza(T.strOr(s["name"])) ?: T.strOr(s["name"]), 12, modifier = Modifier.weight(1f), maxLines = 2); Spacer(Modifier.width(6.dp)); Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { T.jlist(s["lines"]).forEach { Dot(lineColorOf(it as? String)) } } } }
                if (list.isEmpty()) item { Muted(TransitServicesChrome.tr("لا توجد محطة بهذا الاسم.")) }
            }
        }
    }
}

@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable private fun RouteSummary(route: MetroRoute, repo: TransitRepo, onExpense: () -> Unit, onSave: () -> Unit, uri: (String) -> Unit) {
    var expanded by rememberSaveable(route.from, route.to) { mutableStateOf(false) }
    val legs = MetroPresentation.legs(route.steps)
    val hasInter = legs.any { it.stations.size > 2 }; val planned = legs.any { it.line == "line4" }
    RfCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Muted(TransitServicesChrome.tr("ملخص مشوارك"), Modifier.weight(1f), maxLines = 2); Spacer(Modifier.width(6.dp)); SoftPill(if (route.interchanges.isNotEmpty()) TransitServicesChrome.tr("{n} تبديل", mapOf("n" to (route.interchanges.size))) else TransitServicesChrome.tr("مباشر بدون تبديل")) }
        Muted(TransitServicesChrome.tr("من محطة")); Bold(HamzaFix.fixHamza(route.from) ?: route.from, 16); Muted(TransitServicesChrome.tr("إلى محطة")); Bold(HamzaFix.fixHamza(route.to) ?: route.to, 16)
        val p = LocalRafeeq.current
        // The three stats sit in their own padded band: bare label/value
        // columns in the card's spaced column had their lower half cut by
        // the next row (video 2026-12-14). Own background + vertical
        // padding + full 1.5x line heights keep every glyph inside.
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
                .background(p.brand.copy(alpha = 0.06f))
                .padding(horizontal = 6.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            listOf(TransitServicesChrome.tr("التذكرة المسجلة") to "${ltr("${route.fare} ج.م")}", TransitServicesChrome.tr("مدة تقديرية") to TransitServicesChrome.tr("{minutes} د", mapOf("minutes" to (route.minutes))), TransitServicesChrome.tr("محطات المسار") to "${route.count}").forEach { (l, v) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(l, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = mutedColor(), textAlign = TextAlign.Center)
                    Text(v, fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title), fontWeight = FontWeight.ExtraBold, color = tx(), textAlign = TextAlign.Center)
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
        Muted(TransitServicesChrome.tr(MetroFare.TIERS_LINE))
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
                minutes = TransitServicesChrome.tr("{minutes} د", mapOf("minutes" to (route.minutes))),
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
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) { Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Dot(lineColorOf(leg.line)); Bold("${i + 1} · ${TransitServicesChrome.tr(MetroPresentation.LINE_LABEL[leg.line] ?: MetroPresentation.LINE_LABEL["line1"] ?: "")}", 12, modifier = Modifier.weight(1f), maxLines = 2) }; Spacer(Modifier.width(6.dp)); Muted(if (i == 0) TransitServicesChrome.tr("ابدأ من هنا") else TransitServicesChrome.tr("بعد التبديل"), maxLines = 1) }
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
