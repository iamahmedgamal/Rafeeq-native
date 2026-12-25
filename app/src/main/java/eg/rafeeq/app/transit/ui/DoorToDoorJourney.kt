package eg.rafeeq.app.transit.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.i18n.TransitServicesChrome
import eg.rafeeq.app.transit.Catalog
import eg.rafeeq.app.transit.journey.IntercityJourneyPlanner
import eg.rafeeq.app.transit.journey.JourneyFeed
import eg.rafeeq.app.transit.journey.JourneyGraph
import eg.rafeeq.app.transit.journey.JourneyStop
import eg.rafeeq.app.transit.journey.LocalJourney
import eg.rafeeq.app.transit.unified.UnifiedDeparture
import eg.rafeeq.app.transit.unified.UnifiedSeats
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfButtonSecondary
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.RfChip
import eg.rafeeq.app.ui.kit.RfField
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.dividerLine
import eg.rafeeq.trains.EnrStations
import eg.rafeeq.trains.displayAr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.util.Locale

private fun fmt(value: Double): String = String.format(Locale.US, "%.1f", value).removeSuffix(".0")

/** Local-only route stitching against the already returned intercity board. No GPS or extra provider fan-out. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun DoorToDoorJourney(
    day: LocalDate, departures: List<UnifiedDeparture>, onUseRailStation: (String) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    RfCard {
        Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
            RfButtonSecondary(
                text = if (expanded) TransitServicesChrome.tr("اقفل مخطط المشوار") else TransitServicesChrome.tr("مخطط المشوار من وإلى المحطة"),
                modifier = Modifier.fillMaxWidth(), onClick = { expanded = !expanded },
            )
            if (!expanded) return@Column
            val ctx = LocalContext.current.applicationContext
            var attempt by remember { mutableStateOf(0) }
            val data by produceState<Result<JourneyFeed.Loaded>?>(null, ctx, attempt) {
                value = null
                value = withContext(Dispatchers.IO) {
                    try {
                        val loaded = ctx.assets.open(JourneyFeed.ASSET).bufferedReader().use { JourneyFeed.read(it.readText()) }
                        if (loaded == null) Result.failure(IllegalStateException("Invalid attributed feed")) else Result.success(loaded)
                    } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                    catch (failure: Exception) { Result.failure(failure) }
                }
            }
            val feed = data?.getOrNull()
            when {
                data == null -> JourneyNote(TransitServicesChrome.tr("بنجهّز شبكة المواصلات المحلية…"))
                feed == null -> {
                    JourneyNote(TransitServicesChrome.tr("مقدرناش نقرأ شبكة المواصلات المحلية."))
                    RfButtonSecondary(TransitServicesChrome.tr("جرّب تاني"), onClick = { attempt++ })
                }
                !feed.graph.validOn(day) -> JourneyNote(TransitServicesChrome.tr("تاريخ السفر خارج فترة الدليل المحلي المنشور."))
                else -> JourneyPlannerForm(feed, day, departures, onUseRailStation)
            }
        }
    }
}

private data class JourneyRequest(
    val from: IntercityJourneyPlanner.LocalEnd, val to: IntercityJourneyPlanner.LocalEnd,
    val order: JourneyGraph.Order, val ready: Int?, val localOnly: Boolean,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun JourneyPlannerForm(
    feed: JourneyFeed.Loaded, day: LocalDate, departures: List<UnifiedDeparture>, onUseRailStation: (String) -> Unit,
) {
    val graph = feed.graph
    var origin by rememberSaveable { mutableStateOf<String?>(null) }
    var destination by rememberSaveable { mutableStateOf<String?>(null) }
    var atStart by rememberSaveable { mutableStateOf(false) }
    var atEnd by rememberSaveable { mutableStateOf(false) }
    var order by rememberSaveable { mutableStateOf(JourneyGraph.Order.FEWEST_CHANGES) }
    var readyText by rememberSaveable { mutableStateOf("") }
    var request by remember { mutableStateOf<JourneyRequest?>(null) }
    fun clear() { request = null }

    JourneyNote(TransitServicesChrome.tr("المحلي: شبكة القاهرة الكبرى من دليل منشور. وقت الركوب تقديري من نموذج المصدر؛ الانتظار والمشي مش محسوبين."))
    Text(TransitServicesChrome.tr("بداية المشوار"), fontWeight = FontWeight.Bold, fontSize = RafeeqType.body)
    RfChip(TransitServicesChrome.tr("هبدأ من محطة السفر"), selected = atStart, onClick = {
        atStart = !atStart; if (atStart) origin = null; clear()
    })
    if (!atStart) JourneyStopPicker(graph, origin, TransitServicesChrome.tr("اختار موقف القيام المحلي")) {
        origin = it; clear()
    }
    if (!atStart && origin != null) {
        NearbyRailChoices(graph, origin!!, day, onUseRailStation)
    }
    Text(TransitServicesChrome.tr("نهاية المشوار"), fontWeight = FontWeight.Bold, fontSize = RafeeqType.body)
    RfChip(TransitServicesChrome.tr("هنهي عند محطة الوصول"), selected = atEnd, onClick = {
        atEnd = !atEnd; if (atEnd) destination = null; clear()
    })
    if (!atEnd) JourneyStopPicker(graph, destination, TransitServicesChrome.tr("اختار موقف الوصول المحلي")) {
        destination = it; clear()
    }
    val ready = Regex("([0-9]{1,2}):([0-9]{2})").matchEntire(readyText.trim())?.let { m ->
        val h = m.groupValues[1].toInt(); val minute = m.groupValues[2].toInt()
        if (h in 0..23 && minute in 0..59) h * 60 + minute else null
    }
    val validReady = readyText.isBlank() || ready != null
    RfField(
        value = readyText, onValueChange = { readyText = it.take(5); clear() }, modifier = Modifier.fillMaxWidth(),
        label = TransitServicesChrome.tr("وقت بداية المشوار (اختياري)"), placeholder = "08:30",
    )
    if (!validReady) JourneyNote(TransitServicesChrome.tr("اكتب الوقت بصيغة 24 ساعة زي 08:30."))
    Text(TransitServicesChrome.tr("رتّب البدائل"), fontWeight = FontWeight.Bold, fontSize = RafeeqType.body)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (m in JourneyGraph.Order.entries) {
            RfChip(
                when (m) {
                    JourneyGraph.Order.FEWEST_CHANGES -> TransitServicesChrome.tr("أقل تبديل")
                    JourneyGraph.Order.CHEAPEST -> TransitServicesChrome.tr("الأجرة المعلنة")
                    JourneyGraph.Order.RIDE_TIME -> TransitServicesChrome.tr("زمن الركوب")
                    JourneyGraph.Order.BALANCED -> TransitServicesChrome.tr("توازن الأجرة والزمن")
                }, selected = m == order, onClick = { order = m; clear() },
            )
        }
    }
    if (origin != null && destination != null && origin != destination) {
        RfButtonSecondary(TransitServicesChrome.tr("اعرض مشوار داخل القاهرة الكبرى"), modifier = Modifier.fillMaxWidth(),
            onClick = { request = JourneyRequest(IntercityJourneyPlanner.LocalEnd(origin, false),
                IntercityJourneyPlanner.LocalEnd(destination, false), order, null, true) })
    }
    RfButton(
        TransitServicesChrome.tr("ركّب المشوار على رحلات السفر"),
        enabled = departures.isNotEmpty() && validReady,
        modifier = Modifier.fillMaxWidth(),
        onClick = { request = JourneyRequest(IntercityJourneyPlanner.LocalEnd(origin, atStart),
            IntercityJourneyPlanner.LocalEnd(destination, atEnd), order, ready, false) },
    )
    if (departures.isEmpty()) JourneyNote(TransitServicesChrome.tr("اعرض رحلات السفر من البحث فوق الأول."))
    val asked = request
    if (asked != null) {
        val result by produceState<Result<Any>?>(null, asked, departures, day, graph) {
            value = null
            value = withContext(Dispatchers.Default) {
                try {
                    if (asked.localOnly) {
                        val first = asked.from.stopId
                        val last = asked.to.stopId
                        if (first == null || last == null) Result.failure(IllegalArgumentException("Missing stops"))
                        else Result.success(graph.search(first, setOf(last), day, asked.order))
                    } else Result.success(IntercityJourneyPlanner.combine(graph, departures, asked.from, asked.to, day, asked.order, asked.ready))
                } catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                catch (failure: Exception) { Result.failure(failure) }
            }
        }
        when (val answer = result?.getOrNull()) {
            null -> JourneyNote(if (result == null) TransitServicesChrome.tr("بنرتب المسارات المسجلة…") else TransitServicesChrome.tr("معرفناش نركّب المشوار. جرّب اختيار تاني."))
            is JourneyGraph.SearchResult -> {
                if (answer.journeys.isEmpty()) JourneyNote(TransitServicesChrome.tr("مفيش طريق مسجل في حدود البحث للموقفين دول."))
                answer.journeys.forEach { path -> RfCard { LocalJourneyRows(path) } }
                if (answer.limitReached) JourneyNote(TransitServicesChrome.tr("بدائل من بحث محدود؛ مش حصر لكل المسارات الممكنة."))
            }
            is IntercityJourneyPlanner.Results -> {
                if (answer.candidates.isEmpty()) JourneyNote(TransitServicesChrome.tr("مفيش مشوار ظاهر بعد القيود دي."))
                answer.candidates.forEach { c -> RfCard { JourneyCandidateRows(c) } }
                if (answer.limited) JourneyNote(TransitServicesChrome.tr("بدائل من بحث محدود؛ مش حصر لكل المسارات الممكنة."))
            }
        }
    }
    val uri = LocalUriHandler.current
    JourneyNote(feed.publisher + " · " + feed.licence + " · " + feed.version + " · " + feed.readAt)
    JourneyNote(TransitServicesChrome.tr("بيانات المسارات معدّلة من الدليل المنشور؛ مش تتبع حي ولا ضمان تشغيل."))
    RfButtonSecondary(TransitServicesChrome.tr("المصدر"), onClick = { runCatching { uri.openUri(JourneyFeed.SOURCE_URL) }; Unit })
}

@Composable
private fun JourneyStopPicker(graph: JourneyGraph, selected: String?, label: String, change: (String?) -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    val uri = LocalUriHandler.current
    val chosen = selected?.let(graph.stops::get)
    if (chosen != null) {
        Text(chosen.name + " · #" + chosen.id, fontWeight = FontWeight.Bold, fontSize = RafeeqType.body)
        RfButtonSecondary(TransitServicesChrome.tr("غيّر الموقف"), onClick = { change(null); query = "" })
        RfButtonSecondary(TransitServicesChrome.tr("شوف موقع الموقف"), onClick = {
            runCatching { uri.openUri("https://www.google.com/maps/search/?api=1&query=" + chosen.lat + "," + chosen.lon) }; Unit
        })
    } else {
        RfField(query, { query = it; change(null) }, label = label, modifier = Modifier.fillMaxWidth())
        val key = Catalog.searchKey(query)
        val matches = remember(graph, key) {
            if (key.length < 2) emptyList()
            else graph.stops.values.filter {
                Catalog.searchKey(it.ar).contains(key) || Catalog.searchKey(it.en).contains(key)
            }.sortedWith(compareBy<JourneyStop>({ !Catalog.searchKey(it.ar).startsWith(key) && !Catalog.searchKey(it.en).startsWith(key) }, { it.name }, { it.id })).take(8)
        }
        matches.forEach { stop ->
            Text(stop.name + " · #" + stop.id, Modifier.fillMaxWidth().heightIn(min = 48.dp)
                .clickable(role = Role.Button) { change(stop.id) }.padding(8.dp), fontSize = RafeeqType.body)
        }
        if (key.length >= 2 && matches.isEmpty()) JourneyNote(TransitServicesChrome.tr("الموقف مش موجود في دليل القاهرة الكبرى."))
    }
}

/** Candidate ENR pins are exact station records; proximity is not a walking link. User chooses the station. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NearbyRailChoices(graph: JourneyGraph, origin: String, day: LocalDate, onUseRailStation: (String) -> Unit) {
    var open by rememberSaveable(origin) { mutableStateOf(false) }
    RfButtonSecondary(TransitServicesChrome.tr("اقترح محطة قطار ممكن أوصل لقربها"), onClick = { open = !open })
    if (!open) return
    val choices by produceState<List<eg.rafeeq.trains.EnrStation>?>(null, graph, origin, day) {
        value = withContext(Dispatchers.Default) {
            EnrStations.ALL.asSequence().filter { it.hasVerifiedCoordinates && !EnrStations.isEnrServicePoint(it) }
                .filter { graph.nearby(it.latitude, it.longitude).isNotEmpty() }
                .mapNotNull { station ->
                    val access = IntercityJourneyPlanner.access(graph, IntercityJourneyPlanner.LocalEnd(origin, false),
                        IntercityJourneyPlanner.Terminal(station.id, station.displayAr(), station.latitude, station.longitude), day,
                        true, JourneyGraph.Order.FEWEST_CHANGES)
                    if (access.kind == IntercityJourneyPlanner.EndKind.LOCAL_PATH) station to (access.path?.boardings ?: 0) else null
                }.sortedWith(compareBy({ it.second }, { it.first.id })).take(4).map { it.first }.toList()
        }
    }
    if (choices == null) JourneyNote(TransitServicesChrome.tr("بنراجع المسارات المسجلة للمحطات…"))
    else {
        if (choices!!.isEmpty()) JourneyNote(TransitServicesChrome.tr("ملقيناش مشوار محلي مسجل لقرب محطة قطار موثقة."))
        choices!!.forEach { station ->
            RfButtonSecondary(station.displayAr(), onClick = { onUseRailStation(station.displayAr()); open = false })
        }
        JourneyNote(TransitServicesChrome.tr("اختيار محطة يملأ القيام في بحث السفر، مش حجز ولا ضمان إنك تلحق القطار."))
    }
}

@Composable
private fun JourneyCandidateRows(c: IntercityJourneyPlanner.Candidate) {
    Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
        JourneyEndRows(c.before, true)
        HorizontalDivider(color = LocalRafeeq.current.dividerLine)
        Text(c.departure.operatorNameAr + " · " + c.departure.fromName + " " + routeArrow() + " " + c.departure.toName, fontWeight = FontWeight.Bold)
        c.departure.departure?.let { JourneyNote(it.toString().replace('T', ' ')) }
        c.departure.fareEgp?.let {
            JourneyNote(if (c.departure.fareIsStartingPrice) TransitServicesChrome.tr("السعر المعلن يبدأ من {amount} ج.م", mapOf("amount" to fmt(it)))
                else TransitServicesChrome.tr("السعر المعلن للسفر: {amount} ج.م", mapOf("amount" to fmt(it))))
        }
        when (val seats = c.departure.seats) {
            is UnifiedSeats.Count -> JourneyNote(TransitServicesChrome.tr("المقاعد المتبقية: {count}", mapOf("count" to seats.remaining)))
            UnifiedSeats.SoldOut -> JourneyNote(TransitServicesChrome.tr("نفدت المقاعد"))
            else -> JourneyNote(TransitServicesChrome.tr("راجع توافر المقاعد في الحجز الرسمي."))
        }
        val uri = LocalUriHandler.current
        RfButtonSecondary(TransitServicesChrome.tr("راجع الحجز الرسمي ↗"), onClick = {
            runCatching { uri.openUri(c.departure.booking.url) }; Unit
        })
        HorizontalDivider(color = LocalRafeeq.current.dividerLine)
        JourneyEndRows(c.after, false)
        c.knownFareSubtotal?.let {
            JourneyNote(TransitServicesChrome.tr("مجموع الأسعار المعلنة فقط: {amount} ج.م (مش إجمالي مضمون).", mapOf("amount" to fmt(it))))
        }
        c.rideMinutes?.let { JourneyNote(TransitServicesChrome.tr("زمن الركوب التقديري فقط: {minutes} دقيقة.", mapOf("minutes" to fmt(it)))) }
        if (c.connection == IntercityJourneyPlanner.Connection.ESTIMATED_RIDE_EXCEEDS_AVAILABLE) {
            JourneyNote(TransitServicesChrome.tr("زمن الركوب التقديري وحده أكبر من الوقت المتاح قبل السفر."))
        } else if (c.connection != IntercityJourneyPlanner.Connection.AT_TERMINAL) {
            JourneyNote(TransitServicesChrome.tr("اتصال الرحلات غير مؤكد: سيب وقت للمشي والانتظار."))
        }
        // A connector gap always stays explicit even if both ride legs are present.
        if (c.unresolvedCount > 0 || c.before.nearby != null || c.after.nearby != null)
            JourneyNote(TransitServicesChrome.tr("مشوار جزئي — باقي الأجزاء غير متحققة."))
    }
}

@Composable
private fun JourneyEndRows(access: IntercityJourneyPlanner.Access, before: Boolean) {
    Text(if (before) TransitServicesChrome.tr("قبل السفر") else TransitServicesChrome.tr("بعد الوصول"), fontWeight = FontWeight.Bold)
    when (access.kind) {
        IntercityJourneyPlanner.EndKind.AT_TERMINAL -> JourneyNote(access.terminal.name)
        IntercityJourneyPlanner.EndKind.LOCAL_PATH -> {
            access.path?.let { LocalJourneyRows(it) }
            access.nearby?.let { n -> JourneyNote(TransitServicesChrome.tr(
                "فاصل غير متحقق من {stop} للمحطة: {metres} متر بالخط المستقيم؛ مش مسار مشي محسوب.",
                mapOf("stop" to n.stop.name, "metres" to n.straightLineMetres))) }
        }
        IntercityJourneyPlanner.EndKind.NOT_SELECTED -> JourneyNote(TransitServicesChrome.tr("الوجهة المحلية لسه متحددتش."))
        IntercityJourneyPlanner.EndKind.COORDINATES_UNAVAILABLE -> JourneyNote(TransitServicesChrome.tr("إحداثيات محطة السفر مش متاحة من المصدر."))
        IntercityJourneyPlanner.EndKind.NO_LOCAL_PATH -> JourneyNote(TransitServicesChrome.tr("الموقف أو المسار المحلي مش متاح في دليل القاهرة الكبرى."))
        IntercityJourneyPlanner.EndKind.DATE_UNKNOWN -> JourneyNote(TransitServicesChrome.tr("يوم الوصول مش موجود في المصدر."))
        IntercityJourneyPlanner.EndKind.SEARCH_LIMIT -> JourneyNote(TransitServicesChrome.tr("حد البحث وصل قبل التحقق من المرحلة دي."))
    }
}

@Composable
private fun LocalJourneyRows(path: LocalJourney) {
    if (path.legs.isEmpty()) JourneyNote(TransitServicesChrome.tr("الموقف المختار نفسه قريب من المحطة."))
    path.legs.forEachIndexed { i, leg ->
        Text((i + 1).toString() + ". " + leg.pattern.title, fontWeight = FontWeight.Bold, fontSize = RafeeqType.body)
        JourneyNote(leg.board.name + " " + routeArrow() + " " + leg.alight.name)
        leg.rideMinutes?.let { JourneyNote(TransitServicesChrome.tr("ركوب تقديري: {minutes} دقيقة", mapOf("minutes" to fmt(it)))) }
        leg.pattern.fareEgp?.let { JourneyNote(TransitServicesChrome.tr("الأجرة المنشورة: {amount} ج.م", mapOf("amount" to fmt(it)))) }
    }
    path.fareEgp?.let { JourneyNote(TransitServicesChrome.tr("مجموع الأجرة المحلية المنشورة: {amount} ج.م", mapOf("amount" to fmt(it)))) }
}

@Composable
private fun JourneyNote(value: String) {
    Text(value, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = LocalRafeeq.current.mutedText)
}
