package eg.rafeeq.app.support

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.i18n.HomeProfileChrome
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.RfTextAction
import eg.rafeeq.app.ui.kit.ScreenScaffold
import eg.rafeeq.app.ui.kit.SectionTitle
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.action
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.goldText
import eg.rafeeq.app.ui.theme.RafeeqRadius

/**
 * 1.7 support portal, the half that needs no server: the new-ticket form with legacy's own validation, and the
 * status badge vocabulary from utils/tickets.js.
 *
 * The list, the thread and the write are still to come. A ticket saved here lives on the device, and both the
 * confirmation line and its badge say so, because "قيد المراجعة" would claim the team has it.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SupportScreen(
    services: AppServices,
    onBack: (() -> Unit)? = null,
    startNew: Boolean = false,
    startSubmitted: Boolean = false,
    startTicket: String? = null,
    source: TicketSource? = null,
    // Read from the build, so the support metadata can never disagree with the installed version.
    appVersion: String = eg.rafeeq.app.BuildConfig.VERSION_NAME,
    buildNo: String = eg.rafeeq.app.BuildConfig.VERSION_CODE.toString()
) {
    val store = services.store
    val ticketSource: TicketSource = source ?: remember(store) { LocalTicketSource(store) }
    // remember, not rememberSaveable (21 Dec, Muse): TicketLoad is a sealed class of maps and carries no
    // Parcelable/Serializable, so saving it threw on the first rotation. The list reloads from the effect below.
    var load by remember { mutableStateOf<TicketLoad?>(null) }
    var revision by rememberSaveable { mutableStateOf(0) }
    LaunchedEffect(ticketSource, revision) { load = null; load = ticketSource.load() }
    val tickets = (load as? TicketLoad.Loaded)?.items.orEmpty()
    var newOpen by remember { mutableStateOf(startNew) }
    var kind by remember { mutableStateOf(TicketRules.DEFAULT_KIND) }
    var name by remember { mutableStateOf(services.auth.user?.name.orEmpty()) }
    var email by remember { mutableStateOf(services.auth.user?.email.orEmpty()) }
    var text by rememberSaveable { mutableStateOf("") }
    var error by remember {
        mutableStateOf(if (startSubmitted) TicketRules.validate(name, email, text).orEmpty() else "")
    }
    var savedNote by rememberSaveable { mutableStateOf("") }
    var kindMenu by rememberSaveable { mutableStateOf(false) }
    var sel by remember { mutableStateOf(startTicket) }
    var draft by rememberSaveable { mutableStateOf("") }
    var replyNote by rememberSaveable { mutableStateOf("") }
    var sending by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val ctx = androidx.compose.ui.platform.LocalContext.current
    // The suggestion queue's backends (19 Dec 2026): Firestore for the row, the app's own HTTP seam for the
    // barcode counter. Null in a build with no Firebase config, and the card says so.
    val suggestions = remember(services, ctx) {
        eg.rafeeq.app.suggestions.SuggestionWiring.of(services, ctx)
    }

    // The body is one lambda so both frames render exactly the same content.
    // With an onBack the screen takes the shared ScreenScaffold frame
    // («تواصل معانا», back, home logo) and its own «رجوع» button and card
    // title go away — they would duplicate the frame. Without one (embedded)
    // it keeps the old scrolling column and its card title, with no back
    // button of its own, exactly as before.
    val body: @Composable ColumnScope.() -> Unit = {
        RfCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    if (onBack == null) Text(HomeProfileChrome.tr("تواصل معانا"), fontSize = RafeeqType.title, fontWeight = FontWeight.Bold, color = scheme.onSurface)
                }
                Spacer(Modifier.width(RafeeqSpacing.sm))
                RfButton(
                    HomeProfileChrome.tr(if (newOpen) "إلغاء" else "رسالة جديدة"),
                    { newOpen = !newOpen; error = ""; savedNote = "" },
                )
            }
        }

        val cur = tickets.firstOrNull { it.id == sel }
        if (cur != null) {
            Spacer(Modifier.height(12.dp))
            RfCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    RfTextAction(HomeProfileChrome.tr("رجوع"), { sel = null; draft = ""; replyNote = "" })
                    Spacer(Modifier.weight(1f))
                    Text(supportHeading(cur.kind), Modifier.weight(1f).padding(horizontal = RafeeqSpacing.sm), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.Bold, color = scheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.width(RafeeqSpacing.sm))
                    StatusBadge(cur)
                }
                Spacer(Modifier.height(8.dp))
                val messages = listOf(ThreadMessage("user", cur.text, cur.tsMs, cur.localOnly)) + cur.thread
                for (m in messages) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = if (m.by == "staff") Arrangement.Start else Arrangement.End) {
                        Column(Modifier.fillMaxWidth(0.85f), horizontalAlignment = if (m.by == "staff") Alignment.Start else Alignment.End) {
                            Box(
                                Modifier.background(
                                    if (m.by == "staff") scheme.surfaceVariant else scheme.primary,
                                    RoundedCornerShape(eg.rafeeq.app.ui.theme.RafeeqRadius.card)
                                ).padding(horizontal = 10.dp, vertical = 7.dp)
                            ) {
                                Text(m.text, fontSize = RafeeqType.body, color = if (m.by == "staff") scheme.onSurface else scheme.onPrimary)
                            }
                            Text(HomeProfileChrome.tr(if (m.by == "staff") "فريق رفيق" else "أنت"), fontSize = RafeeqType.caption, color = scheme.onSurfaceVariant)
                        }
                    }
                }
                Spacer(Modifier.height(RafeeqSpacing.sm))
                if (!TicketRules.canReply(cur.status)) {
                    MutedText(HomeProfileChrome.tr(TicketRules.CLOSED_NOTE))
                } else {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = draft, onValueChange = { if (it.length <= 900) draft = it }, singleLine = true,
                            placeholder = { Text(HomeProfileChrome.tr("اكتب رسالتك..."), fontSize = RafeeqType.body) },
                            modifier = Modifier.weight(1f), textStyle = LocalTextStyle.current.copy(fontSize = RafeeqType.body), colors = eg.rafeeq.app.ui.kit.rfFieldColors())
                        Spacer(Modifier.width(RafeeqSpacing.sm))
                        RfButton(
                            HomeProfileChrome.tr("إرسال"),
                            {
                                if (draft.isNotBlank() && !sending) scope.launch {
                                    sending = true
                                    val outcome = ticketSource.reply(cur.id, draft, services.clock().toEpochMilli())
                                    // Only a loaded list replaces what is on screen (21 Dec): assigning the
                                    // failure to `load` erased the conversation the person was reading.
                                    if (outcome is TicketLoad.Loaded) {
                                        load = outcome
                                        draft = ""
                                        replyNote = if (ticketSource.sends) TicketRules.SENT_NOTE else TicketRules.LOCAL_NOTE
                                    } else {
                                        replyNote = (outcome as TicketLoad.Failed).message
                                    }
                                    sending = false
                                }
                            },
                            enabled = draft.isNotBlank() && !sending,
                        )
                    }
                    if (replyNote.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        MutedText(HomeProfileChrome.tr(replyNote))
                    }
                }
            }
        }

        // An open thread is the screen: the form and the list would only repeat what it already shows.
        val showList = cur == null
        if (showList && newOpen) {
            Spacer(Modifier.height(12.dp))
            RfCard {
                // The kind picker is legacy's <select>, in its own order (App.jsx:886).
                ExposedDropdownMenuBox(expanded = kindMenu, onExpandedChange = { kindMenu = it }) {
                    OutlinedTextField(
                        value = HomeProfileChrome.tr(kind), onValueChange = {}, readOnly = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = kindMenu) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(), textStyle = LocalTextStyle.current.copy(fontSize = RafeeqType.body), colors = eg.rafeeq.app.ui.kit.rfFieldColors())
                    ExposedDropdownMenu(expanded = kindMenu, onDismissRequest = { kindMenu = false }) {
                        TicketRules.KINDS.forEach { k ->
                            DropdownMenuItem(text = { Text(HomeProfileChrome.tr(k), fontSize = RafeeqType.body) }, onClick = { kindMenu = false; kind = k })
                        }
                    }
                }
                Spacer(Modifier.height(RafeeqSpacing.sm))
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, singleLine = true,
                    placeholder = { Text(HomeProfileChrome.tr("اسمك"), fontSize = RafeeqType.body) },
                    modifier = Modifier.fillMaxWidth(), textStyle = LocalTextStyle.current.copy(fontSize = RafeeqType.body), colors = eg.rafeeq.app.ui.kit.rfFieldColors())
                Spacer(Modifier.height(RafeeqSpacing.sm))
                OutlinedTextField(
                    value = email, onValueChange = { email = it }, singleLine = true,
                    placeholder = { Text(HomeProfileChrome.tr("البريد الإلكتروني"), fontSize = RafeeqType.body) },
                    modifier = Modifier.fillMaxWidth(), textStyle = LocalTextStyle.current.copy(fontSize = RafeeqType.body, textDirection = androidx.compose.ui.text.style.TextDirection.Ltr), colors = eg.rafeeq.app.ui.kit.rfFieldColors())
                Spacer(Modifier.height(RafeeqSpacing.sm))
                OutlinedTextField(
                    value = text, onValueChange = { if (it.length <= 900) text = it }, minLines = 4,
                    placeholder = { Text(HomeProfileChrome.tr("اكتب رسالتك..."), fontSize = RafeeqType.body) },
                    modifier = Modifier.fillMaxWidth(), textStyle = LocalTextStyle.current.copy(fontSize = RafeeqType.body), colors = eg.rafeeq.app.ui.kit.rfFieldColors())
                Spacer(Modifier.height(12.dp))
                if (error.isNotEmpty()) {
                    Text(HomeProfileChrome.tr(error), fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = scheme.error)
                    Spacer(Modifier.height(8.dp))
                }
                RfButton(
                    HomeProfileChrome.tr(if (sending) "بنبعت…" else "إرسال"),
                    {
                        val bad = TicketRules.validate(name, email, text)
                        error = bad.orEmpty()
                        if (bad == null) {
                            val now = services.clock().toEpochMilli()
                            val t = LocalTicket(
                                id = "local-$now", kind = kind, name = name.trim(),
                                email = TicketRules.normaliseEmail(email), text = text.trim(),
                                tsMs = now, updatedMs = now,
                                metaJson = DeviceMetaReader.read(ctx, appVersion, buildNo).toJson().toString()
                            )
                            if (!sending) scope.launch {
                                sending = true
                                val outcome = ticketSource.create(t, services.auth.user?.uid, DeviceMetaReader.read(ctx, appVersion, buildNo))
                                // A failed create is an error line, not the list's state (build review, 25 Dec):
                                // assigning it first turned the whole list into Failed, so one refused ticket hid
                                // every ticket the person already had. Same guard as reply().
                                if (outcome is TicketLoad.Loaded) {
                                    load = outcome
                                    text = ""
                                    newOpen = false
                                    savedNote = if (ticketSource.sends) TicketRules.SENT_NOTE else TicketRules.LOCAL_NOTE
                                } else error = (outcome as TicketLoad.Failed).message
                                sending = false
                            }
                        }
                    },
                    enabled = !sending,
                )
            }
        }

        if (showList) {
            Spacer(Modifier.height(RafeeqSpacing.md))
            eg.rafeeq.app.suggestions.ui.SuggestionQueueCard(
                sender = suggestions.sender,
                source = suggestions.source,
                unavailableLine = HomeProfileChrome.tr(eg.rafeeq.app.products.ProductSheetLogic.REPORT_UNAVAILABLE),
            )
        }

        if (showList && savedNote.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(HomeProfileChrome.tr(savedNote), fontSize = RafeeqType.caption, color = scheme.onSurfaceVariant)
        }

        Spacer(Modifier.height(RafeeqSpacing.md))
        if (showList) SectionTitle(HomeProfileChrome.tr("تذاكرك"))

        if (!showList) {
            // nothing below an open thread
        } else if (load == null) {
            // Loading has its own component (21 Dec): a card of grey text read as an empty record.
            eg.rafeeq.app.ui.kit.LoadingState(
                HomeProfileChrome.tr("جارٍ تحميل سجل المحادثات…"),
                skeletons = false,
            )
        } else if (load is TicketLoad.Failed) {
            RfCard {
                Text(HomeProfileChrome.tr((load as TicketLoad.Failed).message), fontSize = RafeeqType.caption, color = scheme.error)
                Spacer(Modifier.height(8.dp))
                RfTextAction(HomeProfileChrome.tr("حاول تاني"), { revision++ })
            }
        } else if (tickets.isEmpty()) {
            eg.rafeeq.app.ui.kit.EmptyState(
                HomeProfileChrome.tr("لسه مفيش محادثات."),
                HomeProfileChrome.tr("ابعت أول رسالة وهنرد عليك هنا."),
            )
        } else {
            for (t in tickets) {
                RfCard(Modifier.clickable { sel = t.id; newOpen = false; replyNote = "" }) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                supportHeading(t.kind),
                                fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = scheme.onSurface
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                t.text, fontSize = RafeeqType.caption, color = scheme.onSurfaceVariant,
                                maxLines = 2, overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(RafeeqSpacing.sm))
                        StatusBadge(t)
                    }
                }
            }
        }
        // No end spacer (main, 28 Dec 2026): the frame already reserves the pill's band, and the 96dp spacer stacked
        // on top of it left a void under the last row on a screen the pill never touches.
    }
    if (onBack != null) ScreenScaffold(HomeProfileChrome.tr("تواصل معانا"), onBack = onBack) { body() }
    else Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            // Hosted without the frame there is no scaffold reserve, so the band is this column's own padding.
            .padding(RafeeqSpacing.lg)
            .padding(bottom = eg.rafeeq.app.ui.kit.floatingContentBottomPadding()),
    ) { body() }
}

/** The badge vocabulary. A local ticket gets its own state, because nothing has reached the team yet. */
@Composable
fun StatusBadge(t: LocalTicket) {
    val p = LocalRafeeq.current
    val meta = if (t.localOnly) null else TicketRules.statusMeta(t.status)
    // An unknown server status must not crash the badge; it reads as itself, neutrally.
    val label = HomeProfileChrome.tr(if (t.localOnly) "محفوظة على الجهاز" else meta?.label ?: t.status)
    val tone = when (meta?.tone ?: TicketTone.NEUTRAL) {
        TicketTone.GOLD -> p.goldText
        TicketTone.EMERALD -> p.action
        TicketTone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val bg = when (meta?.tone ?: TicketTone.NEUTRAL) {
        TicketTone.GOLD -> p.goldText.copy(alpha = 0.12f)
        TicketTone.EMERALD -> p.action.copy(alpha = 0.12f)
        TicketTone.NEUTRAL -> MaterialTheme.colorScheme.surfaceVariant
    }
    Box(
        Modifier.background(bg, RoundedCornerShape(RafeeqRadius.small)).padding(horizontal = RafeeqSpacing.sm, vertical = 3.dp)
    ) {
        Text(label, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = tone, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** Ticket heading through the dictionary; a service report keeps its service name as data. */
private fun supportHeading(kind: String?): String {
    val h = TicketRules.heading("suggestion", kind, kind)
    return if (h.startsWith("بلاغ: ")) HomeProfileChrome.tr("بلاغ: {service}", mapOf("service" to h.removePrefix("بلاغ: ")))
    else HomeProfileChrome.tr(h)
}
