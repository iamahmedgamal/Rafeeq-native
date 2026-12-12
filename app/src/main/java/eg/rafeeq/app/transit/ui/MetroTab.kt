package eg.rafeeq.app.transit.ui

import eg.rafeeq.app.ui.ltr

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import eg.rafeeq.app.R
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.transit.*
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.cardSurface
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.goldSurface
import eg.rafeeq.app.ui.theme.goldText
import eg.rafeeq.app.ui.theme.selectedBorder
import eg.rafeeq.app.ui.theme.selectedFill
import eg.rafeeq.app.ui.theme.selectedText
import eg.rafeeq.app.util.HamzaFix

private const val SAVED_KEY = "rfq_metro_saved"
private const val RECENT_KEY = "rfq_metro_recent"

@Composable fun MetroTab(repo: TransitRepo, store: KeyValueStore, line4Enabled: Boolean = false) {
    var includeLine4 by rememberSaveable { mutableStateOf(line4Enabled) }
    var panel by rememberSaveable { mutableStateOf<String?>(null) }
    var paxReg by rememberSaveable { mutableStateOf(1) }; var paxSen by rememberSaveable { mutableStateOf(0) }; var paxDis by rememberSaveable { mutableStateOf(0) }
    var options by rememberSaveable { mutableStateOf(false) }
    var from by rememberSaveable { mutableStateOf("") }; var to by rememberSaveable { mutableStateOf("") }
    var picker by rememberSaveable { mutableStateOf<String?>(null) }
    var saved by remember { mutableStateOf(TransitModel.loadList(store.get(SAVED_KEY))) }
    val route = remember(from, to, includeLine4) { if (from.isNotEmpty() && to.isNotEmpty() && from != to) repo.data.solveMetroRoute(from, to, includeLine4) else null }
    LaunchedEffect(route) { if (route != null) store.set(RECENT_KEY, MiniJson.write(TransitModel.recordRecent(TransitModel.loadList(store.get(RECENT_KEY)), from, to))) }
    val uri = LocalUriHandler.current
    Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md)) {
        RfCard {
            Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                // The preview's designed band (trains/SuperJet pattern): Nile → teal
                // with the brass dotted route travelling inside it. Identity colours
                // only, both themes; the dot moves, the card never does.
                val p = LocalRafeeq.current
                Box(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                        .background(Brush.horizontalGradient(listOf(p.nile, p.brand)))
                        .padding(RafeeqSpacing.md),
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                        Text(
                            "رحلتك بالمترو",
                            color = p.paper,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = RafeeqType.title,
                            lineHeight = RafeeqType.lineHeight(RafeeqType.title),
                        )
                        Text(
                            "اختار محطة الركوب والنزول، وهنحسبلك المسار والأجرة وعدد المحطات.",
                            color = p.mint,
                            fontSize = RafeeqType.caption,
                            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                        )
                        MetroRouteDots(dotColor = p.brass, trackColor = p.mint)
                    }
                }
                // Item 4: the station list is empty in this build, so the two pickers were two empty boxes asking to
                // be pressed and answering with nothing. They leave the screen until there are stations to choose.
                if (repo.metroStations.isEmpty()) {
                    Muted("محطات المترو مش متاحة في النسخة دي لسه، فاختيار المحطة مش ظاهر. المسار والأجرة هيشتغلوا أول ما المحطات تتضاف.")
                } else {
                StationButton("محطة الركوب", from) { picker = "from" }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { val t = from; from = to; to = t }, modifier = Modifier.height(48.dp)) {
                        SwapGlyph(color = p.brand)
                        Spacer(Modifier.size(RafeeqSpacing.sm))
                        Text("بدّل المحطتين", fontWeight = FontWeight.Bold, fontSize = RafeeqType.body)
                    }
                }
                StationButton("محطة النزول", to) { picker = "to" }
                }
            }
        }
        if (route != null) RouteSummary(route, repo, onExpense = { logExpense(store, "مترو: $from ← $to", route.fare.toDouble()) }, onSave = { saved = TransitModel.saveTrip(saved, route); store.set(SAVED_KEY, MiniJson.write(saved)) }, uri = { uri.openUri(it) })
        if (route == null) Muted(if (from.isNotEmpty() && to.isNotEmpty() && from == to) "محطة الركوب والنزول نفس المحطة. اختار محطتين مختلفتين." else "اختار من أنهي محطة هتركب وفين هتنزل، وهنحسبلك المسار والأجرة وعدد المحطات.")
        RfCard {
            SmallButton(if (options) "خيارات إضافية ▲" else "خيارات إضافية ▼", { options = !options })
            if (options) Row(Modifier.fillMaxWidth().clickable { includeLine4 = !includeLine4 }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                androidx.compose.material3.Checkbox(includeLine4, { includeLine4 = it }); Body("تضمين محطات الخط الرابع (قيد التنفيذ: حدائق الأشجار - الهرم - الفسطاط)")
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("calc" to "احسب تكلفة مشوارك", "subs" to "باقات المترو", "timeline" to "مسار الخطوط").forEach { (k, l) -> TChip(l, panel == k) { panel = if (panel == k) null else k } }
        }
        if (panel == "calc" && route != null) RfCard {
            Bold("حاسبة تكلفة التذاكر ($from ← $to)", 12)
            listOf(Triple("الجمهور", route.fare, 0), Triple("كبار السن (60–70 سنة)", TransitModel.seniorFare(route.fare), 1), Triple("أصحاب الهمم", 5, 2)).forEach { (lbl, unit, i) ->
                val v = when (i) { 0 -> paxReg; 1 -> paxSen; else -> paxDis }
                fun set(n: Int) { when (i) { 0 -> paxReg = n; 1 -> paxSen = n; else -> paxDis = n } }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Bold("$lbl ($unit ج)", 12); Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { SmallButton("-", { set(maxOf(0, v - 1)) }); Bold("$v", 14); SmallButton("+", { set(v + 1) }, filled = true) } }
            }
            val total = TransitModel.calcTotal(route.fare, paxReg, paxSen, paxDis)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Bold("الإجمالي: $total جنيه", 12); SmallButton("+ سجل في مصاريف مشاويري", { logExpense(store, "مترو: $from ← $to", total.toDouble()) }, filled = true) }
        }
        if (panel == "subs") RfCard {
            Bold("اشتراكات المترو وقطار العاصمة الرسمية (شهري / ربع سنوي / سنوي)", 12)
            SmallButton("دليل الاشتراكات PDF ↗", { uri.openUri("https://files2.mobilitycairo.com/s3fs-public/documents/V2024.05.14%20V1_%20Subscription%20Guide%20.pdf") })
            repo.subscriptions.forEach { g -> Inner {
                Bold(T.strOr(g["group"]), 12)
                @Suppress("UNCHECKED_CAST") (g["items"] as List<JMap>).forEach { it2 ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Body(T.strOr(it2["label"]), 12, modifier = Modifier.weight(1f)); Bold(T.strOr(it2["price"]), 12) }
                    if (T.truthy(it2["note"])) Muted(T.strOr(it2["note"]))
                }
            } }
        }
        if (panel == "timeline") {
            var tl by rememberSaveable { mutableStateOf("line1") }
            RfCard {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) { listOf("line1" to "الخط الأول", "line2" to "الخط الثاني", "line3" to "الخط الثالث").forEach { (k, l) -> TChip(l, tl == k) { tl = k } } }
                repo.metroStations.filter { (it["lines"] as List<*>).contains(tl) }.forEach { s ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Bold("● ${T.strOr(s["name"])}", 12); if ((s["lines"] as List<*>).size > 1) SoftPill("محطة تبادلية") } }
            }
        }
        if (saved.isNotEmpty()) RfCard {
            Bold("مشاويرك المحفوظة:", 12)
            saved.forEach { t -> Inner(onClick = { from = T.strOr(t["from"]); to = T.strOr(t["to"]) }) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Body("${t["from"]} ← ${t["to"]} (${T.strOr(t["fare"])} ج · ${T.strOr(t["count"])} محطة)", 12, bold = true, modifier = Modifier.weight(1f))
                    Icon16(R.drawable.lucide_trash_2, mutedColor(), 14).also { }
                    SmallButton("حذف", { saved = saved.filter { x -> x["id"] != t["id"] }; store.set(SAVED_KEY, MiniJson.write(saved)) })
                } } }
        }
        // Polish (2026-12-10): the «التحقق والتفاصيل» disclosure lived here — sources live
        // only in «مصادر المعلومات» in «حسابي», where the metro fares and subscription guide
        // are listed. The freshness warning stays on the transit screen's own footer.
    }
    picker?.let { which ->
        StationPicker(repo, includeLine4, title = if (which == "from") "اختر محطة الركوب" else "اختر محطة النزول", onPick = { if (which == "from") from = it else to = it; picker = null }, onClose = { picker = null })
    }
}

@Composable private fun StationButton(label: String, value: String, onClick: () -> Unit) {
    val p = LocalRafeeq.current
    val chosen = value.isNotEmpty()
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp))
            .background(if (chosen) p.selectedFill else paperBg())
            .border(1.dp, if (chosen) p.selectedBorder else lineColor(), RoundedCornerShape(14.dp))
            .clickable(onClick = onClick).padding(RafeeqSpacing.md),
    ) {
        Text(
            label,
            color = if (chosen) p.selectedText else mutedColor(),
            fontSize = RafeeqType.caption,
            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
        )
        Text(
            value.ifEmpty { "اختر محطة" },
            color = tx(),
            fontWeight = FontWeight.ExtraBold,
            fontSize = RafeeqType.body,
            lineHeight = RafeeqType.lineHeight(RafeeqType.body),
        )
    }
}

/**
 * The preview's brass dotted route with one dot travelling along it
 * (trains/SuperJet pattern). Internal motion only: line and card stay
 * still, the dot moves right → left, like the Arabic reading direction.
 */
@Composable
private fun MetroRouteDots(modifier: Modifier = Modifier, dotColor: Color, trackColor: Color) {
    // Item 10, the same defect as the SuperJet band: a bright dot rode the track on an infinite transition, so the
    // card recomposed for as long as the screen was open and the dot read as a stray yellow mark. Even track, no
    // traveller.
    Canvas(modifier.fillMaxWidth().height(14.dp)) {
        val y = size.height / 2f
        val step = 14.dp.toPx()
        var x = 4.dp.toPx()
        while (x < size.width - 2.dp.toPx()) {
            drawCircle(trackColor, radius = 2.dp.toPx(), center = Offset(x, y))
            x += step
        }
        drawCircle(dotColor, radius = 2.dp.toPx(), center = Offset(size.width - 6.dp.toPx(), y))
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
    val lines = listOf("all" to "الكل", "line1" to "الخط 1", "line2" to "الخط 2", "line3" to "الخط 3") + if (line4) listOf("line4" to "الخط 4") else emptyList()
    val list = repo.metroStations.filter { s -> (line == "all" || (s["lines"] as List<*>).contains(line)) && (T.trim(q).isEmpty() || T.strOr(s["name"]).contains(T.trim(q))) }
    Dialog(onClose) {
        Column(Modifier.clip(RoundedCornerShape(24.dp)).background(LocalRafeeq.current.cardSurface).padding(16.dp).heightIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Bold(title, 14); SmallButton("إغلاق", onClose) }
            SearchField(q, { q = it }, "اكتب اسم المحطة...")
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(lines) { (k, l) -> TChip(l, line == k) { line = k } } }
            LazyColumn(Modifier.weight(1f, fill = false)) {
                items(list) { s -> Row(Modifier.fillMaxWidth().clickable { onPick(T.strOr(s["name"])) }.padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Bold(HamzaFix.fixHamza(T.strOr(s["name"])) ?: T.strOr(s["name"]), 12); Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) { (s["lines"] as List<*>).forEach { Dot(lineColorOf(it as? String)) } } } }
                if (list.isEmpty()) item { Muted("لا توجد محطة بهذا الاسم.") }
            }
        }
    }
}

@Composable private fun RouteSummary(route: MetroRoute, repo: TransitRepo, onExpense: () -> Unit, onSave: () -> Unit, uri: (String) -> Unit) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    val legs = MetroPresentation.legs(route.steps)
    val hasInter = legs.any { it.stations.size > 2 }; val planned = legs.any { it.line == "line4" }
    RfCard {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Muted("ملخص مشوارك"); SoftPill(if (route.interchanges.isNotEmpty()) "${route.interchanges.size} تبديل" else "مباشر بدون تبديل") }
        Muted("من محطة"); Bold(HamzaFix.fixHamza(route.from) ?: route.from, 16); Muted("إلى محطة"); Bold(HamzaFix.fixHamza(route.to) ?: route.to, 16)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly) {
            listOf("التذكرة المسجلة" to "${ltr("${route.fare} ج.م")}", "مدة تقديرية" to "${route.minutes} د", "محطات المسار" to "${route.count}").forEach { (l, v) -> Column(horizontalAlignment = Alignment.CenterHorizontally) { Muted(l); Bold(v, 16) } }
        }
        val p = LocalRafeeq.current
        Text(
            "${TransitModel.ticketTierName(route.count)} · ${MetroFare.tierLabel(route.count)}",
            Modifier.clip(RoundedCornerShape(50)).background(p.goldSurface)
                .padding(horizontal = RafeeqSpacing.md, vertical = RafeeqSpacing.xs),
            color = p.goldText,
            fontWeight = FontWeight.Bold,
            fontSize = RafeeqType.caption,
            lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
        )
        MetroRouteDots(dotColor = p.brass, trackColor = p.mint)
        Muted(MetroFare.TIERS_LINE)
        // The published tiers are documented for the operator's lines (line 3);
        // lines 1/2 have no operator document, so their fare carries a caution
        // instead of an invented source. Line-3-only routes show tiers as-is.
        if (MetroFare.needsFareCaution(legs.map { it.line })) {
            Muted("أجرة الخط الأول والتاني محسوبة بنفس شرائح التذاكر المسجلة بالتطبيق، أكّدها من المحطة قبل الركوب.")
        }
        Muted("التكلفة حسب التعريفة المسجلة بالتطبيق، راجع التعريفة المعلنة بالمحطة. المدة تقريبية ولا تشمل الانتظار. العدد يشمل محطتي الركوب والنزول.")
        if (planned) Amber("مسار تخطيطي يشمل الخط الرابع قيد التنفيذ، مش رحلة تشغيل حالية على الخط الرابع.")
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { SmallButton("حفظ المشوار", onSave); SmallButton("+ سجل التكلفة", onExpense) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Bold("خطوات الرحلة", 14)
            if (hasInter) SmallButton(if (expanded) "طي المحطات" else "كل المحطات", { expanded = !expanded })
        }
        legs.forEachIndexed { i, leg ->
            if (i > 0) Amber("بدّل في ${leg.stations.firstOrNull() ?: ""} إلى ${MetroPresentation.LINE_LABEL[leg.line] ?: ""}")
            Inner {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) { Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { Dot(lineColorOf(leg.line)); Bold("${i + 1} · ${MetroPresentation.LINE_LABEL[leg.line] ?: MetroPresentation.LINE_LABEL["line1"]}", 12) }; Muted(if (i == 0) "ابدأ من هنا" else "بعد التبديل") }
                leg.stations.forEachIndexed { si, name ->
                    val edge = si == 0 || si == leg.stations.size - 1
                    if (!expanded && !edge) { if (si == 1) Muted("${leg.stations.size - 2} محطات بينية") }
                    else Body(HamzaFix.fixHamza(name) ?: name, 12, bold = edge)
                }
            }
        }
        listOf("اتجاه محطة الركوب" to route.from, "اتجاه محطة النزول" to route.to).forEach { (l, n) ->
            repo.metroStations.firstOrNull { it["name"] == n }?.let { s -> if (T.hasCatalogCoordinates(s["lat"], s["lng"])) SmallButton(l, { uri("https://www.google.com/maps/dir/?api=1&destination=${s["lat"]},${s["lng"]}") }) }
        }
    }
}
