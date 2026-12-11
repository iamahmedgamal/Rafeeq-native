package eg.rafeeq.app.transit.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.transit.*
import eg.rafeeq.app.ui.kit.*
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.actionSoft
import eg.rafeeq.app.ui.theme.goldSurface
import eg.rafeeq.app.ui.theme.goldText
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.warningTime
import kotlinx.coroutines.launch

/**
 * Port of components/CommunityTransit.jsx: the community route list, the add/suggest form and the per-route
 * confirm and report actions. Legacy mounts it at the top of the transit "المواقف" tab, above TransferTips and
 * the Nile bus card, so [HubsTab] renders it first.
 *
 * Legacy reads the routes from Firestore and posts votes and reports to `/api/transit`; that boundary is
 * [TransitCommunityRepository], and [api] is required on purpose: the card is only mounted when a repository that
 * can actually read and write exists, so no screen carries an add, confirm or report control whose backend is
 * missing, and no user ever sees the offline line. [HubsTab] mounts it only when the shell passes a repository.
 *
 * Chips use the kit [RfChip]; this surface adds nothing to TChip.
 */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
fun CommunityTransitCard(
    repo: TransitRepo,
    api: TransitCommunityRepository,
    canWrite: Boolean = true,
    initialFormOpen: Boolean = false,
    nowMs: () -> Long = { System.currentTimeMillis() }
) {
    val pal = LocalRafeeq.current
    val dark = LocalIsDark.current
    val ink = if (dark) Color.White else pal.nile
    val scope = rememberCoroutineScope()

    var routes by remember { mutableStateOf<List<JMap>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var reload by remember { mutableStateOf(0) }
    var showForm by rememberSaveable { mutableStateOf(initialFormOpen) }
    var modeFilter by rememberSaveable { mutableStateOf("all") }
    var mode by rememberSaveable { mutableStateOf("microbus") }
    var provider by rememberSaveable { mutableStateOf("") }
    var lineNo by rememberSaveable { mutableStateOf("") }
    var name by rememberSaveable { mutableStateOf("") }
    var origin by rememberSaveable { mutableStateOf("") }
    var destination by rememberSaveable { mutableStateOf("") }
    var stopsRaw by rememberSaveable { mutableStateOf("") }
    var fare by rememberSaveable { mutableStateOf("") }
    var schedule by rememberSaveable { mutableStateOf("") }
    var notes by rememberSaveable { mutableStateOf("") }
    var serviceClass by rememberSaveable { mutableStateOf("") }
    var lastActionMs by remember { mutableStateOf(0L) }
    var msg by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var reportId by rememberSaveable { mutableStateOf<String?>(null) }
    var reportReason by rememberSaveable { mutableStateOf(Moderation.REPORT_REASONS.first().first) }
    var reportNote by rememberSaveable { mutableStateOf("") }
    var reportProposed by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(api, reload) {
        loading = true
        error = ""
        val r = api.loadRoutes()
        routes = r.routes
        error = r.errorCode?.let { errorText(it) } ?: ""
        loading = false
    }

    val places = remember(repo) { placesOf(repo) }
    val trainClasses = remember(repo) { repo.trainClasses.map { T.strOr(it["label"]) } }
    val suggestions = TransitCommunity.placeSuggestions(mode, places)
    val visible = TransitCommunity.visibleRoutes(routes, modeFilter)

    fun submit() {
        val o = T.trim(origin)
        val d = T.trim(destination)
        val computed = TransitCommunity.autoName(mode, name, provider, lineNo, o, d)
        if (computed.isEmpty() || o.isEmpty() || d.isEmpty()) { msg = TransitCommunity.MSG_MISSING_OD; return }
        if (!Moderation.canSubmitTransitAction(lastActionMs, nowMs(), TransitCommunity.SUBMIT_COOLDOWN_MS)) {
            msg = TransitCommunity.MSG_WAIT_SUBMIT
            return
        }
        if (!canWrite) { msg = TransitCommunity.MSG_NEED_SIGNIN; return }
        val draft = TransitCommunity.draft(mode, name, provider, lineNo, o, d, stopsRaw, fare, schedule, notes, serviceClass)
        busy = true
        msg = ""
        scope.launch {
            val err = api.submitRoute(draft)
            busy = false
            if (err != null) { msg = err; return@launch }
            lastActionMs = nowMs()
            name = ""; origin = ""; destination = ""; stopsRaw = ""; fare = ""; schedule = ""; notes = ""
            serviceClass = ""; lineNo = ""; provider = ""
            showForm = false
            msg = TransitCommunity.MSG_SUBMITTED
            reload++
        }
    }

    fun confirm(routeId: String) {
        if (!Moderation.canSubmitTransitAction(lastActionMs, nowMs(), TransitCommunity.CONFIRM_COOLDOWN_MS)) return
        scope.launch {
            val err = api.confirm(routeId)
            if (err != null) { msg = err; return@launch }
            lastActionMs = nowMs()
            msg = TransitCommunity.MSG_CONFIRMED
            reload++
        }
    }

    fun sendReport(routeId: String) {
        if (!Moderation.canSubmitTransitAction(lastActionMs, nowMs(), TransitCommunity.REPORT_COOLDOWN_MS)) {
            msg = TransitCommunity.MSG_WAIT_REPORT
            return
        }
        busy = true
        scope.launch {
            val err = api.report(routeId, reportReason, T.trim(reportNote), T.trim(reportProposed))
            busy = false
            if (err != null) { msg = err; return@launch }
            lastActionMs = nowMs()
            reportId = null
            reportNote = ""
            reportProposed = ""
            msg = TransitCommunity.MSG_REPORT_SENT
            reload++
        }
    }

    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        RfCard {
            // The preview's designed band (trains/SuperJet/metro pattern): Nile → teal
            // with the brass dotted route travelling inside it. Identity colours
            // only, both themes; the dot moves, the card never does.
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp))
                    .background(Brush.horizontalGradient(listOf(pal.nile, pal.brand)))
                    .padding(RafeeqSpacing.md),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.lucide_bus), null, Modifier.size(17.dp), tint = pal.mint)
                        Text(
                            TransitCommunity.TITLE, color = Color.White, fontWeight = FontWeight.ExtraBold,
                            fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title),
                        )
                    }
                    Text(
                        TransitCommunity.SUBTITLE, color = pal.mint,
                        fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                    )
                    SuggestRouteDots(dotColor = pal.brass, trackColor = pal.mint)
                }
            }
            // The approval award, stated exactly as the server pays it (10 points
            // + notification); nothing larger is promised.
            Text(
                TransitCommunity.POINTS_NOTE,
                Modifier.clip(RoundedCornerShape(50)).background(pal.goldSurface)
                    .padding(horizontal = RafeeqSpacing.md, vertical = RafeeqSpacing.xs),
                fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                fontWeight = FontWeight.Bold, color = pal.goldText,
            )
            RfButton(if (showForm) TransitCommunity.CANCEL else TransitCommunity.ADD, { showForm = !showForm }, Modifier.fillMaxWidth())
        }

        if (msg.isNotEmpty()) Text(
            msg,
            Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp))
                .background(if (dark) pal.brand.copy(alpha = 0.18f) else pal.mint.copy(alpha = 0.5f))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = if (dark) pal.mint else pal.nile
        )

        if (showForm) RfCard {
            Text(TransitCommunity.STEP1, fontSize = RafeeqType.caption, fontWeight = FontWeight.ExtraBold, color = ink)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(horizontal = 2.dp)) {
                items(TransitCommunity.SUGGESTABLE_MODES) { m ->
                    RfChip(m.labelAr, mode == m.id) { mode = m.id; provider = ""; serviceClass = "" }
                }
            }
            val options = TransitCommunity.providerOptions(mode, trainClasses)
            if (options.isNotEmpty()) {
                Text(TransitCommunity.providerLabel(mode), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink)
                SelectField(listOf("") + options, provider, { provider = it },
                    { if (it.isEmpty()) TransitCommunity.OPTIONAL else it })
            }
            Text(TransitCommunity.lineLabel(mode), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink)
            val lineField = mode == "bus"
            Field(
                value = if (lineField) lineNo else name,
                onChange = { if (lineField) lineNo = it else name = it },
                placeholder = if (mode == "bus") TransitCommunity.LINE_BUS_HINT else TransitCommunity.LINE_AUTO_HINT
            )
            Text(TransitCommunity.SERVICE_CLASS_LABEL, fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink)
            SelectField(listOf("") + TransitCommunity.serviceClasses(mode), serviceClass, { serviceClass = it },
                { if (it.isEmpty()) TransitCommunity.SERVICE_CLASS_NONE else it })
            Text(TransitCommunity.STEP3, fontSize = RafeeqType.caption, fontWeight = FontWeight.ExtraBold, color = ink)
            Field(origin, { origin = it }, TransitCommunity.FROM_HINT)
            Field(destination, { destination = it }, TransitCommunity.TO_HINT)
            Text(TransitCommunity.QUICK_PICK, fontSize = RafeeqType.caption, color = mutedColor())
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                suggestions.take(8).forEach { place ->
                    RfChip(place, origin == place || destination == place) {
                        if (origin.isEmpty()) origin = place
                        else if (destination.isEmpty() && origin != place) destination = place
                        else origin = place
                    }
                }
            }
            Text(TransitCommunity.STEP4, fontSize = RafeeqType.caption, fontWeight = FontWeight.ExtraBold, color = ink)
            Field(fare, { fare = it }, TransitCommunity.FARE_HINT)
            Field(schedule, { schedule = it }, TransitCommunity.SCHEDULE_HINT)
            Field(stopsRaw, { stopsRaw = it }, TransitCommunity.STOPS_HINT)
            NotesField(notes, { notes = it }, TransitCommunity.NOTES_HINT)
            RfButton(TransitCommunity.SUBMIT, { submit() }, Modifier.fillMaxWidth(), enabled = !busy)
        }

        if (loading && routes.isEmpty()) LoadingState()
        // A failed load is a line inside the list, not a card: legacy draws it as red text with «حاول تاني» as a link
        // in the same line (App.jsx:863 is the same shape in support). A filled primary button here would read as the
        // app's success colour on the screen where something just went wrong.
        if (error.isNotEmpty()) Row(
            Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(error, fontSize = RafeeqType.caption, color = pal.warningTime, modifier = Modifier.weight(1f, fill = false))
            Text(
                "حاول تاني", fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = pal.warningTime,
                textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                modifier = Modifier.clickable { reload++ }
            )
        }

        if (routes.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(horizontal = 2.dp)) {
            item { RfChip(TransitCommunity.FILTER_ALL, modeFilter == "all") { modeFilter = "all" } }
            items(TransitCommunity.SUGGESTABLE_MODES) { m -> RfChip(m.labelAr, modeFilter == m.id) { modeFilter = m.id } }
        }

        visible.forEach { route ->
            val id = T.strOr(route["id"])
            val (statusLabel, tone) = TransitCommunity.statusOf(route)
            RfCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(T.strOr(route["name"]), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = ink,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Muted(T.strOr(route["origin"]) + " ← " + T.strOr(route["destination"]))
                        // Stored legacy suggestions of fixed-network types keep their
                        // honest mode label; new ones are road types only.
                        val suggester = TransitCommunity.suggesterName(route)
                        Muted(
                            TransitCommunity.modeLabelAr(T.strOr(route["mode"])) +
                                if (suggester.isNotEmpty()) " · " + TransitCommunity.SUGGESTER_PREFIX + suggester else ""
                        )
                    }
                    StatusPill(statusLabel, tone)
                }
                @Suppress("UNCHECKED_CAST")
                val stops = ((route["stops"] as? List<Any?>) ?: emptyList()).filterIsInstance<String>()
                if (stops.isNotEmpty()) Muted(TransitCommunity.STOPS_PREFIX + stops.joinToString(" · "))
                if (T.strOr(route["description"]).isNotEmpty()) Muted(T.strOr(route["description"]))
                val fareLine = TransitCommunity.fareLine(route)
                if (fareLine.isNotEmpty()) Muted(fareLine)
                if (T.strOr(route["schedule"]).isNotEmpty()) Muted(TransitCommunity.SCHEDULE_PREFIX + T.strOr(route["schedule"]))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Muted(TransitCommunity.CONFIRMS_PREFIX + count(route["confirmCount"]))
                    Muted(TransitCommunity.REPORTS_PREFIX + count(route["reportCount"]))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallButton(TransitCommunity.CONFIRM_ACTION, { confirm(id) }, enabled = !busy)
                    SmallButton(TransitCommunity.REPORT_ACTION, {
                        if (reportId == id) reportId = null else {
                            reportId = id
                            reportReason = Moderation.REPORT_REASONS.first().first
                            reportNote = ""
                            reportProposed = ""
                        }
                    }, enabled = !busy)
                }
                if (reportId == id) Inner {
                    SelectField(
                        Moderation.REPORT_REASONS.map { it.first }, reportReason, { reportReason = it },
                        { chosen -> Moderation.REPORT_REASONS.firstOrNull { it.first == chosen }?.second ?: chosen }
                    )
                    if (reportReason == "fare_change" || reportReason == "stops_changed") Field(
                        reportProposed, { reportProposed = it },
                        if (reportReason == "fare_change") TransitCommunity.REPORT_PROPOSED_FARE else TransitCommunity.REPORT_PROPOSED_STOPS
                    )
                    Field(reportNote, { reportNote = it }, TransitCommunity.REPORT_NOTE_HINT)
                    Muted(TransitCommunity.REPORT_DISCLAIMER)
                    RfButton(TransitCommunity.REPORT_SEND, { sendReport(id) }, Modifier.fillMaxWidth(), enabled = !busy)
                }
            }
        }

        // CommunityTransit.jsx:476 - the empty state is its own card with the action inside it, not a second card
        // wrapped around the first: two borders around one message read as a box drawn by mistake.
        if (!loading && error.isEmpty() && visible.isEmpty()) EmptyState(
            TransitCommunity.EMPTY_TITLE, TransitCommunity.EMPTY_HINT,
            action = { RfButton(TransitCommunity.EMPTY_ACTION, { showForm = true }, Modifier.fillMaxWidth()) }
        )
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, placeholder: String) {
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth(), singleLine = true,
        textStyle = TextStyle(fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption)),
        placeholder = { Text(placeholder, fontSize = RafeeqType.caption, color = mutedColor()) },
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = LocalRafeeq.current.brand, unfocusedBorderColor = lineColor())
    )
}

@Composable
private fun NotesField(value: String, onChange: (String) -> Unit, placeholder: String) {
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth(), minLines = 2, maxLines = 4,
        textStyle = TextStyle(fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption)),
        placeholder = { Text(placeholder, fontSize = RafeeqType.caption, color = mutedColor()) },
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = LocalRafeeq.current.brand, unfocusedBorderColor = lineColor())
    )
}

/** Legacy StatusBadge tones: gold, emerald, coral, neutral. */
@Composable
private fun StatusPill(label: String, tone: String) {
    val pal = LocalRafeeq.current
    // Legacy StatusBadge tones mapped onto palette roles (no raw hex):
    // gold stays gold, emerald reads as the brand action, coral as the
    // warning role, neutral as muted text on the soft action surface.
    val (background, foreground) = when (tone) {
        "gold" -> pal.goldSurface to pal.goldText
        "emerald" -> pal.actionSoft to pal.brand
        "coral" -> pal.actionSoft to pal.warningTime
        else -> pal.actionSoft to pal.mutedText
    }
    Text(
        label, Modifier.clip(RoundedCornerShape(50))
            .background(background)
            .padding(horizontal = RafeeqSpacing.sm, vertical = 3.dp),
        fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = foreground,
        maxLines = 1, softWrap = false, textAlign = TextAlign.Center
    )
}

private fun count(value: Any?): String = when (value) {
    null -> "0"
    is Double -> if (value.isNaN()) "0" else value.toInt().toString()
    else -> T.strOr(value).ifEmpty { "0" }
}

private fun errorText(code: String): String =
    if (code == TransitCommunityRepository.OFFLINE) TransitCommunityRepository.OFFLINE else code

/** The bundled places the legacy datalist offers, gathered from the same data the transit tabs use. */
@Suppress("UNCHECKED_CAST")
private fun placesOf(repo: TransitRepo): TransitCommunity.Places {
    val hubs = repo.microbusHubs.map { T.strOr(it["hub"]) }.filter { it.isNotEmpty() }
    val hubRoutes = repo.microbusHubs.flatMap { h -> ((h["routes"] as? List<Any?>) ?: emptyList()).filterIsInstance<String>() }
    val train = repo.trainStations.map { T.strOr(it["name"]) }.filter { it.isNotEmpty() }
    val metro = repo.metroStations.map { T.strOr(it["name"]) }.filter { it.isNotEmpty() }
    val brt = repo.data.brtStations
    val lrt = ((repo.lrtNetworks.firstOrNull { it["id"] == "lrt" }?.get("stations") as? List<Any?>) ?: emptyList())
        .filterIsInstance<JMap>().map { T.strOr(it["name"]) }.filter { it.isNotEmpty() }
    val monorail = repo.lrtNetworks.filter { T.strOr(it["id"]).startsWith("monorail") }
        .flatMap { n -> ((n["stations"] as? List<Any?>) ?: emptyList()).filterIsInstance<JMap>().map { T.strOr(it["name"]) } }
        .filter { it.isNotEmpty() }
    return TransitCommunity.Places(hubs, hubRoutes, train, metro, brt, lrt, monorail)
}

/**
 * The preview's brass dotted route with one dot travelling along it
 * (trains/SuperJet/metro pattern). Internal motion only: line and card stay
 * still, the dot moves right → left, like the Arabic reading direction.
 */
@Composable
private fun SuggestRouteDots(modifier: Modifier = Modifier, dotColor: Color, trackColor: Color) {
    val transition = rememberInfiniteTransition(label = "suggest-route")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(2600, easing = LinearEasing), RepeatMode.Restart),
        label = "suggest-route-progress",
    )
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
        drawCircle(Color.White, radius = 2.dp.toPx(), center = Offset(dotX, y))
    }
}
