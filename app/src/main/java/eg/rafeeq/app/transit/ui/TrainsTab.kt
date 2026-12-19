package eg.rafeeq.app.transit.ui

import eg.rafeeq.app.i18n.TransitServicesChrome

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.share.ShareCards
import eg.rafeeq.app.share.ShareResultButton
import eg.rafeeq.app.transit.*
import eg.rafeeq.app.ui.fusion.FusionPanel
import eg.rafeeq.app.ui.fusion.FusionTokens
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.LocalRafeeq
import androidx.compose.runtime.Composable
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.background

private fun JMap.s(k: String) = T.strOr(this[k])

/** Legacy sub='trains': EnrDatedSamples and the dated price panel. Share card, remote train notes and nearest are NOT ported. The source disclosure was removed (item 13, 2026-12-10) — sources live only in «مصادر المعلومات». */
@Composable fun TrainsTab(repo: TransitRepo) {
    val periods = listOf("all" to TransitServicesChrome.tr("الكل"), "dawn" to TransitServicesChrome.tr("فجراً"), "morning" to TransitServicesChrome.tr("صباحاً"), "afternoon" to TransitServicesChrome.tr("بعد الظهر"), "night" to TransitServicesChrome.tr("مساءً"))
    var period by rememberSaveable { mutableStateOf("all") }; var cls by rememberSaveable { mutableStateOf("all") }
    // The "all" sentinel is a code, never the Arabic label: storing
    // «الكل» broke the English UI, where the option read "All" but the
    // stored value never matched it. Labels go through tr() at render.
    var from by rememberSaveable { mutableStateOf("all") }; var to by rememberSaveable { mutableStateOf("all") }; var q by rememberSaveable { mutableStateOf("") }
    val trains = repo.trains
    val rows = TransitModel.filterTrains(trains, q, period, cls, from, to)
    val stationOpts = listOf("all") + repo.railStations
    val uri = LocalUriHandler.current
    val context = LocalContext.current
    val fareTable = remember { TransitLiveWiring.trainFareTable(context) }
    // Fusion gap between cards; the screen margin is the scaffold's 16dp.
    Column(verticalArrangement = Arrangement.spacedBy(FusionTokens.gap)) {
        EnrDatedSamples(repo)
        // Equal widths (item 7: «شرائح غير متساوية»): a LazyRow sized every chip
        // to its own label, so the row read as ragged. Five fixed choices fit
        // one row, so each gets the same share of it; the class row scrolls
        // only when a pack carries more classes than fit.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            periods.forEach { (k, l) -> TChip(l, period == k, Modifier.weight(1f)) { period = k } }
        }
        // Ten classes in the pack, so this row keeps scrolling: one row, every
        // chip the same width (item 7: «شرائح غير متساوية») instead of each
        // sized to its own label.
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(repo.trainClasses) { c -> TChip(TransitServicesChrome.tr(c.s("label")), cls == c.s("id"), Modifier.widthIn(min = 96.dp)) { cls = c.s("id") } } }
        FusionPanel {
            SmallButton(TransitServicesChrome.tr("موقع الحجز الرسمي (سكك حديد مصر) ↗"), { uri.openUri("https://obs.enr.gov.eg") }, filled = true)
            // Same field as metro and SuperJet (Muse, 2026-12-19: «قطارات نصوص عائمة»): a labelled tile, not a
            // bare «من: الكل» row. The options still open in the inline dropdown they always did.
            TransitSelectField(TransitServicesChrome.tr("من"), TransitServicesChrome.tr("اختار محطة"), stationOpts, selected = from, onSelect = { from = it }) {
                if (it == "all") TransitServicesChrome.tr("الكل") else TransitServicesChrome.tr(it)
            }
            TransitSelectField(TransitServicesChrome.tr("إلى"), TransitServicesChrome.tr("اختار محطة"), stationOpts, selected = to, onSelect = { to = it }) {
                if (it == "all") TransitServicesChrome.tr("الكل") else TransitServicesChrome.tr(it)
            }
            SearchField(q, { q = it }, TransitServicesChrome.tr("ابحث برقم القطار أو المحطة أو الدرجة (مثال: 2023، تالجو، بشتيل، أسيوط)..."))
        }
        if (from != "all" && to != "all") {
            val enrEngine = remember(from, to) { TransitLiveWiring.enrEngine({ from }, { to }) }
            LiveSeatsBoardSection(TransitServicesChrome.tr("المقاعد الحية — سكك حديد مصر"), enrEngine, "enr", from, to)
        }
        Amber(TransitServicesChrome.tr("الدليل السابق ومحطاته، غير مراجع بالكامل"))
        Amber(TransitServicesChrome.tr("الدليل اللي تحت فيه مواعيد قديمة أو متعارضة — العينات المؤرخة فوق هي المرجع، واتأكد قبل الحجز."))
        if (rows.isEmpty()) Muted(TransitServicesChrome.tr("مفيش قطارات مطابقة للبحث ده."))
        rows.forEach { (i, leg) -> val t = trains[i]
            val flag = repo.enr.recordFlag(t)
            // Fusion panel surface (radius 18, 16dp sides) around the
            // whole detail card. Not the literal FusionTripCard ticket:
            // a train row carries verification flags, manual-entry and
            // unconfirmed-data warnings, the stops disclosure, share,
            // dated price samples and the fare line, and its price is
            // often honestly undocumented («السعر الحالي غير موثق») —
            // the ticket's one-line price slot would clip that sentence
            // or tempt an invented fare. Seats are not in this data at
            // all, so no seat status is printed here; live seats stay
            // in LiveSeatsBoardSection above, from their own source.
            FusionPanel {
                // The trip card's head, in the train list too (main, 19 Dec): the departure and the arrival are the
                // largest things in the row and the travel time sits over the line between them, exactly as in the
                // ticket a bus gets. The verification flags below stay — they are why this row is a panel and not a
                // plain ticket, and dropping them would trade an honest row for a pretty one.
                TrainTimesHeader(
                    depart = T.strOr(leg.dep).trim(),
                    arrive = T.strOr(leg.arr).trim(),
                    fromName = if (from == "all") leg.stops.firstOrNull()?.let { T.strOr(it) } ?: "" else from,
                    toName = if (to == "all") leg.stops.lastOrNull()?.let { T.strOr(it) } ?: "" else to,
                )
                Bold(TransitServicesChrome.tr("قطار {no}", mapOf("no" to t.s("no"))) + " — " + (if (flag == "الدرجة غير مؤكدة") TransitServicesChrome.tr("الدرجة حسب موقع الحجز") else TransitServicesChrome.tr(t.s("type"))), 14)
                if (flag.isNotEmpty()) SoftPill(TransitServicesChrome.tr(flag))
                Muted(t.s("line"))
                if ((t["contentEdit"] as? JMap)?.get("verification") == "unconfirmed")
                    ManualEntryNote(t, TransitServicesChrome.tr("اتعدّلت يدويًا ولسه ما اتأكدتش"), TransitServicesChrome.tr(" راجع الجهة لتاريخ رحلتك."))
                val legTimes = listOfNotNull(
                    T.strOr(leg.dep).trim().takeIf { it.isNotEmpty() }?.let { TransitServicesChrome.tr("قيام {departure}", mapOf("departure" to (it))) },
                    T.strOr(leg.arr).trim().takeIf { it.isNotEmpty() }?.let { TransitServicesChrome.tr("وصول {arrival}", mapOf("arrival" to (it))) }
                )
                if (legTimes.isNotEmpty())
                    Body((if (leg.scheduled) TransitServicesChrome.tr("المواعيد المجدولة") else TransitServicesChrome.tr("مواعيد استرشادية من الدليل")) + ": " + legTimes.joinToString(" · "))
                if (T.truthy(t["unconfirmed"])) Amber(TransitServicesChrome.tr("بيانات القطار غير مؤكدة رسمياً — اتأكد من موقع الحجز الرسمي لتاريخ رحلتك."))
                RoutePrice.routePriceLabel(t).takeIf { it.isNotEmpty() }?.let { Amber(it) }
                if (T.truthy(t["sampleDate"])) Amber(TransitServicesChrome.tr("عينة مواعيد وأسعار ليوم {date}. المواعيد تتغير حسب اليوم والموسم — اتأكد قبل الحجز.", mapOf("date" to DateFormat.dmy(t.s("sampleDate")))))
                var open by rememberSaveable(t.s("no"), i) { mutableStateOf(false) }
                SmallButton(if (open) TransitServicesChrome.tr("المحطات والمواعيد ▲") else TransitServicesChrome.tr("المحطات والمواعيد ▼"), { open = !open })
                // Share this train as a clean card with the download link. Only the
                // published price travels, and only when it carries a reading date.
                ShareResultButton(TransitServicesChrome.tr("شارك القطار"), kind = "train") {
                    ShareCards.train(
                        no = t.s("no"),
                        from = if (from == "all") leg.stops.firstOrNull()?.let { T.strOr(it) } ?: "" else from,
                        to = if (to == "all") leg.stops.lastOrNull()?.let { T.strOr(it) } ?: "" else to,
                        dateLabel = if (T.truthy(t["sampleDate"])) DateFormat.dmy(t.s("sampleDate")) else "",
                        depart = T.strOr(leg.dep).trim(),
                        arrive = T.strOr(leg.arr).trim(),
                        duration = "",
                        classes = if (T.truthy(t["priceVerifiedAt"]) && t.s("price").isNotBlank())
                            listOf(t.s("type").ifBlank { TransitServicesChrome.tr("السعر المنشور") } to t.s("price"))
                        else emptyList(),
                        english = eg.rafeeq.app.i18n.Strings.lang == "en",
                    )
                }
                if (open) Inner {
                    leg.stops.forEachIndexed { k, name ->
                        val st = leg.stopTimes.getOrNull(k) as? Map<*, *>
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            val stopArr = T.strOr(st?.get("arrival")).trim()
                            val stopDep = T.strOr(st?.get("departure")).trim()
                            val stopTimes = when {
                                stopArr.isNotEmpty() && stopDep.isNotEmpty() -> "$stopArr / $stopDep"
                                stopArr.isNotEmpty() -> TransitServicesChrome.tr("وصول {arrival}", mapOf("arrival" to (stopArr)))
                                stopDep.isNotEmpty() -> TransitServicesChrome.tr("قيام {departure}", mapOf("departure" to (stopDep)))
                                else -> ""
                            }
                            Body(T.strOr(name), 12, modifier = Modifier.weight(1f))
                            if (stopTimes.isNotEmpty()) Muted(stopTimes)
                        }
                    }
                    Muted(TransitServicesChrome.tr("محطة بلا توقيت = التوقيت غير متوفر."))
                }
                val sample = repo.enr.sampleFor(t, trains)
                // Instinct 2026-12-09, answer 4: the SOURCE date under the published price, plus our
                // reading date (the row's priceVerifiedAt). No structured source date exists, so «غير مذكور».
                if (from != "all" && to != "all") TrainFareLine(fareTable.lookupByNames(from, to))
                if (sample == null && T.truthy(t["priceVerifiedAt"])) { Bold(TransitServicesChrome.tr("السعر المنشور: {v}", mapOf("v" to t.s("price"))), 12) }
                else if (sample == null) { Bold(TransitServicesChrome.tr("السعر الحالي غير موثق — راجع منصة الحجز الرسمية قبل السفر"), 12); repo.enr.note(t).takeIf { it.isNotEmpty() }?.let { Amber(it) } }
                else Inner {
                    Bold(TransitServicesChrome.tr("عينة أسعار من موقع الحجز الرسمي"), 12)
                    sample.forEach { l -> Body(TransitServicesChrome.tr("إلى {station}: {hint}", mapOf("station" to (l.to), "hint" to (repo.enr.formatClasses(l.classes)))) + (if (l.dep != null) TransitServicesChrome.tr(" · قيام {departure} حسب الموقع", mapOf("departure" to (l.dep))) else "") + (if (l.depDiffers) TransitServicesChrome.tr(" (موعد الدليل {dep}، راجع الفرق قبل السفر)", mapOf("dep" to t.s("dep"))) else "")) }
                }
            }
        }
        val railSource = repo.sources["rail"] as? JMap
        if (railSource != null) {
            val verifiedAt = T.strOr(railSource["verifiedAt"])
            if (verifiedAt.isNotEmpty()) Muted(CatalogEvidence.railDataDate(verifiedAt))
        }
        TransportPricesPanel("train")
    }
}

/**
 * Departure and arrival as the trip card draws them, for a train row that has to keep its verification notes: the two
 * times large at the ends, the travel time over a line between them, and the train icon — because the train is the
 * vehicle a person is choosing (main, 19 Dec). Nulls draw nothing rather than a guess.
 */
@Composable
private fun TrainTimesHeader(depart: String, arrive: String, fromName: String, toName: String) {
    if (depart.isBlank() && arrive.isBlank()) return
    val p = LocalRafeeq.current
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Text(depart.ifBlank { "—" }, fontSize = RafeeqType.heading, lineHeight = RafeeqType.lineHeight(RafeeqType.heading), fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (fromName.isNotBlank()) Text(fromName, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                val minutes = trainMinutes(depart, arrive)
                if (minutes != null) Text(
                    if (minutes >= 60) "${minutes / 60}س ${minutes % 60}د" else "${minutes}د",
                    fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.mutedText, maxLines = 1,
                )
                Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).clip(CircleShape).background(p.brand))
                    Box(Modifier.weight(1f).height(2.dp).background(p.brand))
                    Box(Modifier.size(6.dp).clip(CircleShape).background(p.brand))
                }
            }
            Column(Modifier.weight(1f)) {
                Text(arrive.ifBlank { "—" }, fontSize = RafeeqType.heading, lineHeight = RafeeqType.lineHeight(RafeeqType.heading), fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (toName.isNotBlank()) Text(toName, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.mutedText, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

/** Minutes between two «HH:mm» wall-clock times, across midnight when the train lands the next day. */
private fun trainMinutes(depart: String, arrive: String): Int? {
    fun parse(v: String): Int? {
        val m = Regex("^(\\d{1,2}):(\\d{2})$").find(v.trim()) ?: return null
        val h = m.groupValues[1].toIntOrNull() ?: return null
        val min = m.groupValues[2].toIntOrNull() ?: return null
        if (h > 23 || min > 59) return null
        return h * 60 + min
    }
    val a = parse(depart) ?: return null
    val b = parse(arrive) ?: return null
    val d = if (b >= a) b - a else b + 24 * 60 - a
    return d.takeIf { it > 0 }
}
