package eg.rafeeq.app.transit.ui

import eg.rafeeq.app.i18n.TransitServicesChrome

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import eg.rafeeq.app.ui.theme.actionSoftText
import eg.rafeeq.app.ui.theme.calmCardAccent
import eg.rafeeq.app.ui.theme.statusBadgeBorder
import eg.rafeeq.app.ui.theme.statusBadgeFill
import eg.rafeeq.app.ui.theme.statusBadgeText
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.warningTime
import kotlinx.coroutines.launch
import eg.rafeeq.app.ui.theme.RafeeqRadius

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
        if (busy) return
        if (!Moderation.canSubmitTransitAction(lastActionMs, nowMs(), TransitCommunity.CONFIRM_COOLDOWN_MS)) return
        busy = true
        scope.launch {
            val err = api.confirm(routeId)
            busy = false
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
            // Solid Nile band, same as the other transit sections.
            Box(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(RafeeqRadius.control))
                    .background(pal.nile)
                    .padding(horizontal = RafeeqSpacing.sm, vertical = RafeeqSpacing.md),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm), verticalAlignment = Alignment.CenterVertically) {
                        Icon(painterResource(R.drawable.rf_transport_bus), null, Modifier.size(16.dp), tint = pal.mint)
                        Text(
                            TransitServicesChrome.tr(TransitCommunity.TITLE), color = Color.White, fontWeight = FontWeight.Bold,
                            fontSize = RafeeqType.title, lineHeight = RafeeqType.lineHeight(RafeeqType.title),
                            modifier = Modifier.weight(1f), maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Text(
                        TransitServicesChrome.tr(TransitCommunity.SUBTITLE), color = pal.mint,
                        fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                    )
                }
            }
            // The approval award, stated exactly as the server pays it (10 points
            // + notification); nothing larger is promised.
            Text(
                TransitServicesChrome.tr(TransitCommunity.POINTS_NOTE),
                Modifier.clip(RoundedCornerShape(50)).background(pal.statusBadgeFill).border(1.dp, pal.statusBadgeBorder, RoundedCornerShape(50))
                    .padding(horizontal = RafeeqSpacing.sm, vertical = RafeeqSpacing.xs),
                fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption),
                fontWeight = FontWeight.Bold, color = pal.statusBadgeText,
            )
            RfButton(TransitServicesChrome.tr(if (showForm) TransitCommunity.CANCEL else TransitCommunity.ADD), { showForm = !showForm }, Modifier.fillMaxWidth())
        }

        if (msg.isNotEmpty()) Text(
            TransitServicesChrome.tr(msg),
            Modifier.fillMaxWidth().clip(RoundedCornerShape(RafeeqRadius.row))
                .background(if (dark) pal.brand.copy(alpha = 0.18f) else pal.mint.copy(alpha = 0.5f))
                .padding(horizontal = 12.dp, vertical = 8.dp),
            fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = if (dark) pal.mint else pal.nile
        )

        if (showForm) RfCard {
            Text(TransitServicesChrome.tr(TransitCommunity.STEP1), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = ink)
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 2.dp)) {
                items(TransitCommunity.SUGGESTABLE_MODES) { m ->
                    RfChip(TransitServicesChrome.tr(m.labelAr), mode == m.id) { mode = m.id; provider = ""; serviceClass = "" }
                }
            }
            val options = TransitCommunity.providerOptions(mode, trainClasses)
            if (options.isNotEmpty()) {
                Text(TransitServicesChrome.tr(TransitCommunity.providerLabel(mode)), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink)
                SelectField(listOf("") + options, provider, { provider = it },
                    { if (it.isEmpty()) TransitServicesChrome.tr(TransitCommunity.OPTIONAL) else TransitServicesChrome.tr(it) })
            }
            Text(TransitServicesChrome.tr(TransitCommunity.lineLabel(mode)), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink)
            val lineField = mode == "bus"
            Field(
                value = if (lineField) lineNo else name,
                onChange = { if (lineField) lineNo = it else name = it },
                placeholder = TransitServicesChrome.tr(if (mode == "bus") TransitCommunity.LINE_BUS_HINT else TransitCommunity.LINE_AUTO_HINT)
            )
            Text(TransitServicesChrome.tr(TransitCommunity.SERVICE_CLASS_LABEL), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = ink)
            SelectField(listOf("") + TransitCommunity.serviceClasses(mode), serviceClass, { serviceClass = it },
                { if (it.isEmpty()) TransitServicesChrome.tr(TransitCommunity.SERVICE_CLASS_NONE) else TransitServicesChrome.tr(it) })
            Text(TransitServicesChrome.tr(TransitCommunity.STEP3), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = ink)
            Field(origin, { origin = it }, TransitServicesChrome.tr(TransitCommunity.FROM_HINT))
            Field(destination, { destination = it }, TransitServicesChrome.tr(TransitCommunity.TO_HINT))
            Text(TransitServicesChrome.tr(TransitCommunity.QUICK_PICK), fontSize = RafeeqType.caption, color = mutedColor())
            androidx.compose.foundation.layout.FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                suggestions.take(8).forEach { place ->
                    RfChip(TransitServicesChrome.tr(place), origin == place || destination == place) {
                        if (origin.isEmpty()) origin = place
                        else if (destination.isEmpty() && origin != place) destination = place
                        else origin = place
                    }
                }
            }
            Text(TransitServicesChrome.tr(TransitCommunity.STEP4), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = ink)
            Field(fare, { fare = it }, TransitServicesChrome.tr(TransitCommunity.FARE_HINT))
            Field(schedule, { schedule = it }, TransitServicesChrome.tr(TransitCommunity.SCHEDULE_HINT))
            Field(stopsRaw, { stopsRaw = it }, TransitServicesChrome.tr(TransitCommunity.STOPS_HINT))
            NotesField(notes, { notes = it }, TransitServicesChrome.tr(TransitCommunity.NOTES_HINT))
            RfButton(TransitServicesChrome.tr(TransitCommunity.SUBMIT), { submit() }, Modifier.fillMaxWidth(), enabled = !busy)
        }

        if (loading && routes.isEmpty()) LoadingState()
        // A failed load is a line inside the list, not a card: legacy draws it as red text with «حاول تاني» as a link
        // in the same line (App.jsx:863 is the same shape in support). A filled primary button here would read as the
        // app's success colour on the screen where something just went wrong.
        if (error.isNotEmpty()) Row(
            Modifier.fillMaxWidth().padding(vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(TransitServicesChrome.tr(error), fontSize = RafeeqType.caption, color = pal.warningTime, modifier = Modifier.weight(1f, fill = false))
            Text(
                TransitServicesChrome.tr("حاول تاني"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold, color = pal.warningTime,
                textDecoration = androidx.compose.ui.text.style.TextDecoration.Underline,
                modifier = Modifier.heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically).clickable { reload++ }.padding(horizontal = 8.dp)
            )
        }

        if (routes.isNotEmpty()) LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), contentPadding = PaddingValues(horizontal = 2.dp)) {
            item { RfChip(TransitServicesChrome.tr(TransitCommunity.FILTER_ALL), modeFilter == "all") { modeFilter = "all" } }
            items(TransitCommunity.SUGGESTABLE_MODES) { m -> RfChip(TransitServicesChrome.tr(m.labelAr), modeFilter == m.id) { modeFilter = m.id } }
        }

        visible.forEach { route ->
            val id = T.strOr(route["id"])
            val (statusLabel, tone) = TransitCommunity.statusOf(route)
            RfCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(T.strOr(route["name"]), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = ink,
                            maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Muted(T.strOr(route["origin"]) + " " + routeArrow() + " " + T.strOr(route["destination"]))
                        // Stored legacy suggestions of fixed-network types keep their
                        // honest mode label; new ones are road types only.
                        val suggester = TransitCommunity.suggesterName(route)
                        Muted(
                            TransitServicesChrome.tr(TransitCommunity.modeLabelAr(T.strOr(route["mode"]))) +
                                if (suggester.isNotEmpty()) " · " + TransitServicesChrome.tr(TransitCommunity.SUGGESTER_PREFIX) + suggester else ""
                        )
                    }
                    StatusPill(TransitServicesChrome.tr(statusLabel), tone)
                }
                @Suppress("UNCHECKED_CAST")
                val stops = ((route["stops"] as? List<Any?>) ?: emptyList()).filterIsInstance<String>()
                if (stops.isNotEmpty()) Muted(TransitServicesChrome.tr(TransitCommunity.STOPS_PREFIX) + stops.joinToString(" · "))
                if (T.strOr(route["description"]).isNotEmpty()) Muted(T.strOr(route["description"]))
                val fareLine = TransitCommunity.fareLine(route)
                if (fareLine.isNotEmpty()) Muted(TransitServicesChrome.tr(fareLine))
                if (T.strOr(route["schedule"]).isNotEmpty()) Muted(TransitServicesChrome.tr(TransitCommunity.SCHEDULE_PREFIX) + T.strOr(route["schedule"]))
                androidx.compose.foundation.layout.FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Muted(TransitServicesChrome.tr(TransitCommunity.CONFIRMS_PREFIX) + count(route["confirmCount"]))
                    Muted(TransitServicesChrome.tr(TransitCommunity.REPORTS_PREFIX) + count(route["reportCount"]))
                }
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallButton(TransitServicesChrome.tr(TransitCommunity.CONFIRM_ACTION), { confirm(id) }, enabled = !busy)
                    SmallButton(TransitServicesChrome.tr(TransitCommunity.REPORT_ACTION), {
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
                        // The stored value stays the reason code; only the label the user reads is translated.
                        { chosen -> Moderation.REPORT_REASONS.firstOrNull { it.first == chosen }?.second?.let { TransitServicesChrome.tr(it) } ?: chosen }
                    )
                    if (reportReason == "fare_change" || reportReason == "stops_changed") Field(
                        reportProposed, { reportProposed = it },
                        TransitServicesChrome.tr(if (reportReason == "fare_change") TransitCommunity.REPORT_PROPOSED_FARE else TransitCommunity.REPORT_PROPOSED_STOPS)
                    )
                    Field(reportNote, { reportNote = it }, TransitServicesChrome.tr(TransitCommunity.REPORT_NOTE_HINT))
                    Muted(TransitServicesChrome.tr(TransitCommunity.REPORT_DISCLAIMER))
                    RfButton(TransitServicesChrome.tr(TransitCommunity.REPORT_SEND), { sendReport(id) }, Modifier.fillMaxWidth(), enabled = !busy)
                }
            }
        }

        // CommunityTransit.jsx:476 - the empty state is its own card with the action inside it, not a second card
        // wrapped around the first: two borders around one message read as a box drawn by mistake.
        if (!loading && error.isEmpty() && visible.isEmpty()) EmptyState(
            TransitServicesChrome.tr(TransitCommunity.EMPTY_TITLE), TransitServicesChrome.tr(TransitCommunity.EMPTY_HINT),
            action = { RfButton(TransitServicesChrome.tr(TransitCommunity.EMPTY_ACTION), { showForm = true }, Modifier.fillMaxWidth()) }
        )
    }
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, placeholder: String) {
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth(), singleLine = true,
        textStyle = TextStyle(fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption)),
        placeholder = { Text(placeholder, fontSize = RafeeqType.caption, color = mutedColor()) },
        shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.control),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = LocalRafeeq.current.brand, unfocusedBorderColor = lineColor())
    )
}

@Composable
private fun NotesField(value: String, onChange: (String) -> Unit, placeholder: String) {
    OutlinedTextField(
        value, onChange, Modifier.fillMaxWidth(), minLines = 2, maxLines = 4,
        textStyle = TextStyle(fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption)),
        placeholder = { Text(placeholder, fontSize = RafeeqType.caption, color = mutedColor()) },
        shape = RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.control),
        colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = LocalRafeeq.current.brand, unfocusedBorderColor = lineColor())
    )
}

/** Legacy StatusBadge tones: gold, emerald, coral, neutral. */
@Composable
private fun StatusPill(label: String, tone: String) {
    val pal = LocalRafeeq.current
    // Legacy StatusBadge tones mapped onto palette roles (no raw hex):
    // the old gold tone reads as the mint status badge (gold is reserved for
    // the next prayer), emerald as the brand action, coral as the
    // warning role, neutral as muted text on the soft action surface.
    val (background, foreground) = when (tone) {
        "gold" -> pal.statusBadgeFill to pal.statusBadgeText
        // The wash follows the theme now, so the ink on it does too: brand is 2.01:1 and slate-400 4.29:1 on the
        // dark wash, while calmCardAccent (mint) is 8.06:1, paper 10.21:1 and warningTime (amber-300) 7.63:1.
        "emerald" -> pal.actionSoft to pal.calmCardAccent
        "coral" -> pal.actionSoft to pal.warningTime
        else -> pal.actionSoft to pal.actionSoftText
    }
    Text(
        TransitServicesChrome.tr(label), Modifier.clip(RoundedCornerShape(50))
            .background(background)
            .padding(horizontal = RafeeqSpacing.md, vertical = 6.dp),
        fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = foreground,
        maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center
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

