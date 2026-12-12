package eg.rafeeq.app.transit.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.transit.*
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.RfChip

private fun JMap.s(k: String) = T.strOr(this[k])

/** Legacy sub='trains': EnrDatedSamples and the dated price panel. Share card, remote train notes and nearest are NOT ported. The source disclosure was removed (item 13, 2026-12-10) — sources live only in «مصادر المعلومات». */
@Composable fun TrainsTab(repo: TransitRepo) {
    val periods = listOf("all" to "الكل", "dawn" to "فجراً", "morning" to "صباحاً", "afternoon" to "بعد الظهر", "night" to "مساءً")
    var period by remember { mutableStateOf("all") }; var cls by remember { mutableStateOf("all") }
    var from by remember { mutableStateOf("الكل") }; var to by remember { mutableStateOf("الكل") }; var q by remember { mutableStateOf("") }
    val trains = repo.trains
    val rows = TransitModel.filterTrains(trains, q, period, cls, from, to)
    val stationOpts = listOf("الكل") + repo.railStations
    val uri = LocalUriHandler.current
    val context = LocalContext.current
    val fareTable = remember { TransitLiveWiring.trainFareTable(context) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        EnrDatedSamples(repo)
        Amber("الدليل السابق ومحطاته، غير مراجع بالكامل")
        Amber("الدليل التالي فيه أرقام ومواعيد قديمة أو متعارضة. الاحتفاظ بالصفوف مش تأكيد لها. العينات المؤرخة فوق مرتبطة باتجاه وتاريخ ودرجة، ومش إذن بتعميمها على يوم تاني.")
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(periods) { (k, l) -> TChip(l, period == k) { period = k } } }
        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) { items(repo.trainClasses) { c -> TChip(c.s("label"), cls == c.s("id")) { cls = c.s("id") } } }
        RfCard {
            SmallButton("موقع الحجز الرسمي (سكك حديد مصر) ↗", { uri.openUri("https://obs.enr.gov.eg") }, filled = true)
            SelectField(stationOpts, from, { from = it }, { if (it == "الكل") "من: الكل" else "من: $it" })
            SelectField(stationOpts, to, { to = it }, { if (it == "الكل") "إلى: الكل" else "إلى: $it" })
            SearchField(q, { q = it }, "ابحث برقم القطار أو المحطة أو الدرجة (مثال: 2023، تالجو، بشتيل، أسيوط)...")
        }
        if (from != "الكل" && to != "الكل") {
            val enrEngine = remember(from, to) { TransitLiveWiring.enrEngine({ from }, { to }) }
            LiveSeatsBoardSection("المقاعد الحية — سكك حديد مصر", enrEngine, "enr", from, to)
        }
        if (rows.isEmpty()) Muted("مفيش قطارات مطابقة للبحث ده.")
        rows.forEach { (i, leg) -> val t = trains[i]
            val flag = repo.enr.recordFlag(t)
            RfCard {
                Bold("قطار ${t.s("no")} — " + (if (flag == "الدرجة غير مؤكدة") "الدرجة حسب موقع الحجز" else t.s("type")), 14)
                if (flag.isNotEmpty()) SoftPill(flag)
                Muted(t.s("line"))
                if ((t["contentEdit"] as? JMap)?.get("verification") == "unconfirmed")
                    ManualEntryNote(t, "اتعدّلت يدويًا ولسه ما اتأكدتش", " رقم القطار ومحطاته محفوظة؛ المصدر القديم مش اعتماد للمواعيد أو الدرجة المعدلة. راجع الجهة لتاريخ رحلتك.")
                val legTimes = listOfNotNull(
                    T.strOr(leg.dep).trim().takeIf { it.isNotEmpty() }?.let { "قيام $it" },
                    T.strOr(leg.arr).trim().takeIf { it.isNotEmpty() }?.let { "وصول $it" }
                )
                if (legTimes.isNotEmpty())
                    Body((if (leg.scheduled) "المواعيد المجدولة" else "مواعيد استرشادية من الدليل") + ": " + legTimes.joinToString(" · "))
                if (T.truthy(t["unconfirmed"])) Amber("بيانات القطار غير مؤكدة رسمياً — اتأكد من موقع الحجز الرسمي لتاريخ رحلتك.")
                RoutePrice.routePriceLabel(t).takeIf { it.isNotEmpty() }?.let { Amber(it); Muted("تاريخ المصدر: غير مذكور · اتقرا يوم " + DateFormat.dmy(t.s("priceFetchedAt"))) }
                if (T.truthy(t["sampleDate"])) Amber("عينة مواعيد وأسعار ليوم ${DateFormat.dmy(t.s("sampleDate"))} من موقع الحجز الرسمي (اتقرا ${DateFormat.dmy(t.s("checkedAt"))}). المواعيد تتغير حسب اليوم والموسم — اتأكد قبل الحجز.")
                var open by remember { mutableStateOf(false) }
                SmallButton(if (open) "المحطات والمواعيد ▲" else "المحطات والمواعيد ▼", { open = !open })
                if (open) Inner {
                    leg.stops.forEachIndexed { k, name ->
                        val st = leg.stopTimes.getOrNull(k) as? Map<*, *>
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            val stopArr = T.strOr(st?.get("arrival")).trim()
                            val stopDep = T.strOr(st?.get("departure")).trim()
                            val stopTimes = when {
                                stopArr.isNotEmpty() && stopDep.isNotEmpty() -> "$stopArr / $stopDep"
                                stopArr.isNotEmpty() -> "وصول $stopArr"
                                stopDep.isNotEmpty() -> "قيام $stopDep"
                                else -> ""
                            }
                            Body(T.strOr(name), 12, modifier = Modifier.weight(1f))
                            if (stopTimes.isNotEmpty()) Muted(stopTimes)
                        }
                    }
                    Muted("المحطة اللي من غير توقيت معناها إن التوقيت مش متوفر من مصدر موثوق. راجع الحجز الرسمي لتاريخ رحلتك.")
                    EvidenceLine(linkedMapOf<String, Any?>("sourceUrl" to T.strOr(t["scheduleSource"]).ifEmpty { "https://obs.enr.gov.eg/" }, "verifiedAt" to t["scheduleVerifiedAt"]))
                }
                val sample = repo.enr.sampleFor(t, trains)
                // Instinct 2026-12-09, answer 4: the SOURCE date under the published price, plus our
                // reading date (the row's priceVerifiedAt). No structured source date exists, so «غير مذكور».
                if (from != "الكل" && to != "الكل") TrainFareLine(fareTable.lookupByNames(from, to))
                if (sample == null && T.truthy(t["priceVerifiedAt"])) { Bold("السعر المنشور: ${t.s("price")}", 12); Muted("تاريخ المصدر: غير مذكور · اتقرا يوم " + DateFormat.dmy(t.s("priceVerifiedAt"))) }
                else if (sample == null) { Bold("السعر الحالي غير موثق — راجع منصة الحجز الرسمية قبل السفر", 12); repo.enr.note(t).takeIf { it.isNotEmpty() }?.let { Amber(it) } }
                else Inner {
                    Bold("عينة أسعار من موقع الحجز الرسمي", 12)
                    sample.forEach { l -> Body("إلى ${l.to}: ${repo.enr.formatClasses(l.classes)}" + (if (l.dep != null) " · قيام ${l.dep} حسب الموقع" else "") + (if (l.depDiffers) " (موعد الدليل ${t.s("dep")}، راجع الفرق قبل السفر)" else "")) }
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
