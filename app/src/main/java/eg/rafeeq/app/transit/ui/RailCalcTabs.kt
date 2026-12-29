package eg.rafeeq.app.transit.ui

import eg.rafeeq.app.i18n.TransitServicesChrome

import eg.rafeeq.app.ui.ltr

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.transit.*
import eg.rafeeq.app.R
import eg.rafeeq.app.ui.kit.RfCard
import androidx.compose.material3.Icon
import androidx.compose.ui.res.painterResource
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
    // The trip already written to the expense log on this screen (see the button below).
    var loggedTrip by remember { mutableStateOf("") }
    val solved = if (from == to) null else repo.data.solveBrtRoute(from, to)
    val shown = TransitModel.filterBrt(stations, q)
    val brt = repo.brt
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        RfCard {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f)) { Bold(TransitServicesChrome.tr(brt["name"]?.toString() ?: ""), 14); Muted(TransitServicesChrome.tr("{n} {stations} · طول المسار {km} كم · يومياً 6 ص – 12 م (كل {freq} دقيقة)", mapOf("n" to stations.size, "stations" to TransitServicesChrome.tr(eg.rafeeq.app.i18n.ArabicCount.stations(stations.size)), "km" to T.strOr(brt["lengthKm"]), "freq" to "5–10"))) }
                }
            Inner {
                Bold(TransitServicesChrome.tr("حاسبة مسار وتذكرة الأتوبيس الترددي (BRT)"), 12)
                TransitSelectField(TransitServicesChrome.tr("من"), TransitServicesChrome.tr("اختار محطة"), stations, selected = from, onSelect = { from = it }) { TransitServicesChrome.tr(it) }
                // The swap button every other from/to pair has (Muse, 2026-12-19: «غيابه في LRT»).
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    TransitSwapButton(TransitServicesChrome.tr("بدّل المحطتين")) { val t = from; from = to; to = t }
                }
                TransitSelectField(TransitServicesChrome.tr("إلى"), TransitServicesChrome.tr("اختار محطة"), stations, selected = to, onSelect = { to = it }) { TransitServicesChrome.tr(it) }
                if (from == to) Muted(TransitServicesChrome.tr("محطة الركوب والنزول نفس المحطة. اختار محطتين مختلفتين."))
                else if (solved != null) {
                    if (solved.fare != null) BrandPill(TransitServicesChrome.tr("التذكرة: {fare} ج.م", mapOf("fare" to ltr("${solved.fare}")))) else SoftPill(TransitServicesChrome.tr("التذكرة: راجع المحطة"))
                    Bold(TransitServicesChrome.tr("{count} {stations} · ~{minutes} {mins}", mapOf("count" to (solved.count), "stations" to TransitServicesChrome.tr(eg.rafeeq.app.i18n.ArabicCount.stations(solved.count)), "minutes" to (solved.minutes), "mins" to TransitServicesChrome.tr(eg.rafeeq.app.i18n.ArabicCount.minutes(solved.minutes)))), 12)
                    if (solved.fare != null) {
                        // One trip, one line (Claude's review, item 33): the button used to log on every press with
                        // nothing to say it had, so a double tap was two expenses and a wrong one was invisible.
                        // It records once, then says so and stops taking presses until the pair changes.
                        val tripKey = "$from|$to|${solved.fare}"
                        SmallButton(
                            if (loggedTrip == tripKey) TransitServicesChrome.tr("اتسجلت ✓") else TransitServicesChrome.tr("+ سجل التكلفة"),
                            {
                                logExpense(store, TransitServicesChrome.tr("ترددي BRT: {from} ← {to}", mapOf("from" to (from), "to" to (to))), solved.fare.toDouble())
                                loggedTrip = tripKey
                            },
                            enabled = loggedTrip != tripKey,
                        )
                    }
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
    // Keyed on initialNet (build review, 25 Dec): the tab kept the network it was first opened with, so a tariff or
    // net that changed underneath it never showed.
    var net by remember(initialNet) { mutableStateOf(initialNet) }
    fun names(id: String): List<String> = T.jmaps(nets.firstOrNull { it["id"] == id }?.get("stations")).map { it.s("name") }.filter { it.isNotEmpty() }
    // Keyed on net, not remembered bare (review item 4, 25 Dec): the two stations were read once for the network
    // the tab opened with, so a network that changed underneath left stations from the old line and the calculator
    // priced a trip between two stations that are not on the line it was solving. A change of net now starts the
    // new line's own default pair.
    var from by remember(net) { mutableStateOf(if (net == "lrt") "عدلي منصور" else names(net).firstOrNull() ?: "") }
    var to by remember(net) { mutableStateOf(if (net == "lrt") "مدينة الفنون والثقافة" else names(net).let { it.getOrElse(minOf(5, it.size - 1)) { "" } }) }
    // The trip already written to the expense log on this tab (see the button below).
    var loggedTrip by remember(net) { mutableStateOf("") }
    val solved = if (from == to) null else repo.data.solveLrtOrMonorailRoute(net, from, to)
    val uri = LocalUriHandler.current
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        RfCard {
            Bold(TransitServicesChrome.tr("حاسبة رحلات قطار العاصمة (LRT) والمونوريل"), 12)
            // All three line chips fit the card's full width at once: in a scrolling row the third chip was cut
            // at the edge with only «ه» of «مونوريل غرب النيل» showing and no scroll cue at all (screenshot review
            // 2026-12-18). Three known lines never need a scroll row to hide one of them.
            //
            // IntrinsicSize.Min + fillMaxHeight, not weights alone (Claude's design review, 23 Dec): a weight
            // distributes WIDTH. It never equalises height, so a chip whose name wrapped to three lines stood taller
            // than its neighbours while this comment claimed the row stayed level - the comment was wrong, not the
            // drawing. The row now measures its tallest chip and every chip fills that height.
            Row(
                Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                nets.forEach { n -> val id = n.s("id")
                    Box(Modifier.weight(1f).fillMaxHeight()) {
                        TChip(
                            when (id) { "lrt" -> TransitServicesChrome.tr("قطار العاصمة LRT"); "monorail_east" -> TransitServicesChrome.tr("مونوريل شرق النيل"); else -> TransitServicesChrome.tr("مونوريل غرب النيل") },
                            net == id,
                            // heightIn, not height: a two-line label inside a fixed 48dp chip clipped (review,
                            // 20 Dec). fillMaxHeight then takes the row's tallest height, so the three are level.
                            Modifier.fillMaxWidth().fillMaxHeight(),
                            // The whole name, however many lines it needs (main, 23 Dec, run 837): at one line
                            // each of the three drew as «قطار العا…» / «مونوريل …» / «مونوريل غ…». The names are
                            // «قطار العاصمة LRT» · «مونوريل شرق النيل» · «مونوريل غرب النيل» and none of them may
                            // end in an ellipsis. The chips keep the widths their weights give them.
                            labelMaxLines = Int.MAX_VALUE,
                        ) { net = id; val l = names(id); from = l.firstOrNull() ?: ""; to = l.getOrElse(minOf(5, l.size - 1)) { "" } }
                    }
                }
            }
            TransitSelectField(TransitServicesChrome.tr("من"), TransitServicesChrome.tr("اختار محطة"), names(net), selected = from, onSelect = { from = it }) { TransitServicesChrome.tr(it) }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                TransitSwapButton(TransitServicesChrome.tr("بدّل المحطتين")) { val t = from; from = to; to = t }
            }
            TransitSelectField(TransitServicesChrome.tr("إلى"), TransitServicesChrome.tr("اختار محطة"), names(net), selected = to, onSelect = { to = it }) { TransitServicesChrome.tr(it) }
            if (from == to) Muted(TransitServicesChrome.tr("محطة الركوب والنزول نفس المحطة. اختار محطتين مختلفتين."))
            else if (solved != null) Inner {
                // Review, 20 Dec (item 15): the fare pill sat alone on its own row — a 35dp lozenge with the rest
                // of the line empty. It shares the row with the count line now, so neither is a lone island.
                // The floating «R» pill stands on the physical right, and this fare chip is the first child of a
                // row that starts at the physical right - so the chip's own corner was under the button (main,
                // 23 Dec, run 837: chip 741-1002 x 2070-2139, button 978-1122 x 1980-2124). A fixed line cannot be
                // scrolled clear, so it keeps the one reserve: absolutePadding(right), because «end» is the
                // physical LEFT in Arabic.
                Row(
                    Modifier.fillMaxWidth().absolutePadding(right = eg.rafeeq.app.ui.EdgeClearance.FAB_END_RESERVE_DP.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    if (solved.fare == null) SoftPill(TransitServicesChrome.tr("التعريفة غير معلنة")) else BrandPill(TransitServicesChrome.tr("التذكرة: {fare} ج.م", mapOf("fare" to ltr("${solved.fare}"))))
                    Bold(TransitServicesChrome.tr("{count} {stations} · ~{minutes} {mins}", mapOf("count" to (solved.count), "stations" to TransitServicesChrome.tr(eg.rafeeq.app.i18n.ArabicCount.stations(solved.count)), "minutes" to (solved.minutes), "mins" to TransitServicesChrome.tr(eg.rafeeq.app.i18n.ArabicCount.minutes(solved.minutes)))), 12, modifier = Modifier.weight(1f))
                }
                if (solved.otherFareUnpublished) Muted(TransitServicesChrome.tr("{stations} تبادلية مع المونوريل، وتعريفة المونوريل مش معلنة على صفحة رسمية — السعر اللي فوق لتذكرة {operator} لوحدها، ولو كمّلت بالمونوريل دي تذكرة تانية.", mapOf("stations" to solved.interchangeStations.joinToString(TransitServicesChrome.tr("، ")), "operator" to TransitServicesChrome.tr(if (net == "lrt") "القطار الكهربائي" else "المونوريل"))))
                if (solved.fare != null) {
                    // Same guard as the BRT tab (Claude's review, item 33): one trip, one line, and the button says
                    // it took it instead of quietly taking it again.
                    val tripKey = "${solved.from}|${solved.to}|${solved.fare}|$net"
                    SmallButton(
                        if (loggedTrip == tripKey) TransitServicesChrome.tr("اتسجلت ✓") else TransitServicesChrome.tr("+ سجل التكلفة"),
                        {
                            logExpense(store, "${solved.from} ← ${solved.to}", solved.fare.toDouble())
                            loggedTrip = tripKey
                        },
                        enabled = loggedTrip != tripKey,
                    )
                }
            }
        }
        nets.forEach { n -> RfCard {
            val st = T.jmaps(n["stations"])
            // The line's own name gets the card's full width on its own
            // line(s) — beside the count pill it was clipped mid-name
            // (screenshot review 2026-12-18) — and the route endpoints
            // under it say which line these stations belong to, so the
            // list below never floats without a line name or a route.
            // Endpoints come from the station data itself, never typed
            // here, so a data update cannot leave a stale route behind.
            Bold(HamzaFix.fixHamza(n.s("name")) ?: n.s("name"), 14, modifier = Modifier.fillMaxWidth(), maxLines = 3)
            val firstStation = st.firstOrNull()?.s("name")?.takeIf { it.isNotEmpty() }
            val lastStation = st.lastOrNull()?.s("name")?.takeIf { it.isNotEmpty() }
            if (firstStation != null && lastStation != null && firstStation != lastStation) {
                Muted(
                    TransitServicesChrome.tr(HamzaFix.fixHamza(firstStation) ?: firstStation) +
                        " " + routeArrow() + " " +
                        TransitServicesChrome.tr(HamzaFix.fixHamza(lastStation) ?: lastStation),
                    maxLines = 2,
                )
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SoftPill(TransitServicesChrome.tr("{n} {stations}", mapOf("n" to (st.size), "stations" to TransitServicesChrome.tr(eg.rafeeq.app.i18n.ArabicCount.stations(st.size)))))
                // weight(1f, fill = false): a long fares label wraps inside its own pill instead of pushing the
                // count pill off the card, and a short one stays as wide as its words (Claude's design review, 23
                // Dec: with plain weight(1f) the pill's background stretched across the whole remaining row, so a
                // two-word fare drew a wide empty lozenge).
                if (T.truthy(n["faresUnannounced"])) SoftPill(TransitServicesChrome.tr("التعريفة مش معلنة على صفحة رسمية."), Modifier.weight(1f, fill = false))
                else if (n.s("fares").isNotEmpty()) SoftPill(n.s("fares"), Modifier.weight(1f, fill = false))
            }
            if (T.truthy(n["hours"])) Muted(n.s("hours"))
            // Compact station rows: one Column child, so the card's own
            // 8dp child gap does not reappear between every station —
            // each row is exactly the 48dp touch floor, hairline
            // included inside it, numbered and start-aligned like a
            // route list instead of centred floating buttons with
            // voids between them (46-lrt-bottom, Ahmed 2026-12-18: no
            // shift anywhere, full-width content, bottom clearance
            // only). The external-link icon says the tap leaves the app
            // for Maps (the same mark every other external link here
            // carries); a station with no verified coordinates keeps the
            // same 48dp row and the same empty arrow column, minus the
            // tap, so the list never
            // alternates tappable rows with plain text of half the
            // height (monorail west: 7 of 13 plain).
            Column(Modifier.fillMaxWidth()) {
                st.forEachIndexed { idx, s -> val has = T.hasCatalogCoordinates(s["lat"], s["lng"])
                    val stationName = TransitServicesChrome.tr(HamzaFix.fixHamza(s.s("name")) ?: s.s("name"))
                    // The row grows to fit the name instead of cutting it: a long Arabic station name at 320dp
                    // was clipped to its first line, and a station whose name is half-printed is worse than a row
                    // taller than 48dp. The floor stays 48dp, so the touch target never shrinks.
                    Box(Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                .then(
                                    if (has) Modifier.clickable(role = Role.Button) {
                                        runCatching { uri.openUri("https://www.google.com/maps/dir/?api=1&destination=${s.s("lat")},${s.s("lng")}") }
                                    } else Modifier
                                )
                                .padding(horizontal = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Muted("${idx + 1}", Modifier.width(24.dp), maxLines = 1)
                            Body(stationName, 12, bold = true, modifier = Modifier.weight(1f), maxLines = 2)
                            // Fixed 24dp arrow column (P3, 22 Dec): the external-link
                            // mark is an icon, not a text glyph at whatever size the
                            // font gives it, and a station without coordinates keeps
                            // the same empty column — the name column ends at the
                            // same edge on every row instead of alternating between
                            // a trailing arrow and a void.
                            Box(Modifier.width(24.dp), contentAlignment = Alignment.Center) {
                                if (has) {
                                    Icon(
                                        painter = painterResource(R.drawable.rf_external_link),
                                        contentDescription = null,
                                        tint = mutedColor(),
                                        modifier = Modifier.size(16.dp),
                                    )
                                }
                            }
                        }
                        if (idx < st.lastIndex) {
                            // Inset to the name column (P3, 22 Dec): 4dp row padding
                            // + 24dp number + 8dp gap at the start, 4dp at the end,
                            // so the hairline runs under the names, not edge to edge.
                            Box(
                                Modifier.align(Alignment.BottomCenter)
                                    .fillMaxWidth()
                                    .padding(start = 36.dp, end = 4.dp)
                                    .height(1.dp)
                                    .background(lineColor()),
                            )
                        }
                    }
                }
            }
        } }
    }
}
