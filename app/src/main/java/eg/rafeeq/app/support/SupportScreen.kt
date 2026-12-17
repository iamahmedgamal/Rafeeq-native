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
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.ScreenScaffold
import eg.rafeeq.app.ui.kit.SectionTitle
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.action
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.goldText
import eg.rafeeq.app.i18n.LanesChrome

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
    var load by rememberSaveable { mutableStateOf<TicketLoad?>(null) }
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
                    if (onBack == null) Text(LanesChrome.tr("تواصل معانا"), fontSize = RafeeqType.title, fontWeight = FontWeight.Bold, color = scheme.onSurface)
                    MutedText(LanesChrome.tr("اقتراح، مشكلة، أو سؤال؟ ابعت وهنرد عليك هنا في المحادثة."))
                }
                Spacer(Modifier.width(RafeeqSpacing.sm))
                Button(onClick = { newOpen = !newOpen; error = ""; savedNote = "" }, shape = RoundedCornerShape(12.dp)) {
                    Text(if (newOpen) LanesChrome.tr("إلغاء") else LanesChrome.tr("رسالة جديدة"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold)
                }
            }
        }

        val cur = tickets.firstOrNull { it.id == sel }
        if (cur != null) {
            Spacer(Modifier.height(10.dp))
            RfCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { sel = null; draft = ""; replyNote = "" }) { Text(LanesChrome.tr("رجوع"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.weight(1f))
                    Text(TicketRules.heading("suggestion", cur.kind, cur.kind), Modifier.weight(1f).padding(horizontal = RafeeqSpacing.sm), fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), fontWeight = FontWeight.Bold, color = scheme.onSurface, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.width(RafeeqSpacing.sm))
                    StatusBadge(cur)
                }
                Spacer(Modifier.height(6.dp))
                val messages = listOf(ThreadMessage("user", cur.text, cur.tsMs, cur.localOnly)) + cur.thread
                for (m in messages) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = if (m.by == "staff") Arrangement.Start else Arrangement.End) {
                        Column(Modifier.fillMaxWidth(0.85f), horizontalAlignment = if (m.by == "staff") Alignment.Start else Alignment.End) {
                            Box(
                                Modifier.background(
                                    if (m.by == "staff") scheme.surfaceVariant else scheme.primary,
                                    RoundedCornerShape(14.dp)
                                ).padding(horizontal = 10.dp, vertical = 7.dp)
                            ) {
                                Text(m.text, fontSize = RafeeqType.body, color = if (m.by == "staff") scheme.onSurface else scheme.onPrimary)
                            }
                            Text(if (m.by == "staff") LanesChrome.tr("فريق رفيق") else LanesChrome.tr("أنت"), fontSize = RafeeqType.caption, color = scheme.onSurfaceVariant)
                        }
                    }
                }
                Spacer(Modifier.height(RafeeqSpacing.sm))
                if (!TicketRules.canReply(cur.status)) {
                    MutedText(LanesChrome.tr(TicketRules.CLOSED_NOTE))
                } else {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = draft, onValueChange = { if (it.length <= 900) draft = it }, singleLine = true,
                            placeholder = { Text(LanesChrome.tr("اكتب رسالتك..."), fontSize = RafeeqType.body) },
                            modifier = Modifier.weight(1f), textStyle = LocalTextStyle.current.copy(fontSize = RafeeqType.body)
                        )
                        Spacer(Modifier.width(RafeeqSpacing.sm))
                        Button(
                            onClick = {
                                if (draft.isNotBlank() && !sending) scope.launch {
                                    sending = true
                                    val outcome = ticketSource.reply(cur.id, draft, services.clock().toEpochMilli())
                                    load = outcome
                                    // Only a loaded list proves the reply landed; a failure keeps the draft.
                                    if (outcome is TicketLoad.Loaded) {
                                        draft = ""
                                        replyNote = if (ticketSource.sends) TicketRules.SENT_NOTE else TicketRules.LOCAL_NOTE
                                    } else replyNote = (outcome as TicketLoad.Failed).message
                                    sending = false
                                }
                            },
                            enabled = draft.isNotBlank() && !sending, shape = RoundedCornerShape(12.dp)
                        ) { Text(LanesChrome.tr("إرسال"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold) }
                    }
                    if (replyNote.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        MutedText(LanesChrome.tr(replyNote))
                    }
                }
            }
        }

        // An open thread is the screen: the form and the list would only repeat what it already shows.
        val showList = cur == null
        if (showList && newOpen) {
            Spacer(Modifier.height(10.dp))
            RfCard {
                // The kind picker is legacy's <select>, in its own order (App.jsx:886).
                ExposedDropdownMenuBox(expanded = kindMenu, onExpandedChange = { kindMenu = it }) {
                    OutlinedTextField(
                        value = kind, onValueChange = {}, readOnly = true,
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = kindMenu) },
                        modifier = Modifier.fillMaxWidth().menuAnchor(), textStyle = LocalTextStyle.current.copy(fontSize = RafeeqType.body)
                    )
                    ExposedDropdownMenu(expanded = kindMenu, onDismissRequest = { kindMenu = false }) {
                        TicketRules.KINDS.forEach { k ->
                            DropdownMenuItem(text = { Text(LanesChrome.tr(k), fontSize = RafeeqType.body) }, onClick = { kindMenu = false; kind = k })
                        }
                    }
                }
                Spacer(Modifier.height(RafeeqSpacing.sm))
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, singleLine = true,
                    placeholder = { Text(LanesChrome.tr("اسمك"), fontSize = RafeeqType.body) },
                    modifier = Modifier.fillMaxWidth(), textStyle = LocalTextStyle.current.copy(fontSize = RafeeqType.body)
                )
                Spacer(Modifier.height(RafeeqSpacing.sm))
                OutlinedTextField(
                    value = email, onValueChange = { email = it }, singleLine = true,
                    placeholder = { Text(LanesChrome.tr("البريد الإلكتروني"), fontSize = RafeeqType.body) },
                    modifier = Modifier.fillMaxWidth(), textStyle = LocalTextStyle.current.copy(fontSize = RafeeqType.body, textDirection = androidx.compose.ui.text.style.TextDirection.Ltr)
                )
                Spacer(Modifier.height(RafeeqSpacing.sm))
                OutlinedTextField(
                    value = text, onValueChange = { if (it.length <= 900) text = it }, minLines = 4,
                    placeholder = { Text(LanesChrome.tr("اكتب رسالتك..."), fontSize = RafeeqType.body) },
                    modifier = Modifier.fillMaxWidth(), textStyle = LocalTextStyle.current.copy(fontSize = RafeeqType.body)
                )
                Spacer(Modifier.height(10.dp))
                if (error.isNotEmpty()) {
                    Text(LanesChrome.tr(error), fontSize = RafeeqType.caption, fontWeight = FontWeight.SemiBold, color = scheme.error)
                    Spacer(Modifier.height(6.dp))
                }
                Button(
                    onClick = {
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
                                load = outcome
                                if (outcome is TicketLoad.Loaded) {
                                    text = ""
                                    newOpen = false
                                    savedNote = if (ticketSource.sends) TicketRules.SENT_NOTE else TicketRules.LOCAL_NOTE
                                } else error = (outcome as TicketLoad.Failed).message
                                sending = false
                            }
                        }
                    },
                    enabled = !sending,
                    shape = RoundedCornerShape(12.dp)
                ) { Text(if (sending) LanesChrome.tr("بنبعت…") else LanesChrome.tr("إرسال"), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold) }
            }
        }

        if (showList && savedNote.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(LanesChrome.tr(savedNote), fontSize = RafeeqType.caption, color = scheme.onSurfaceVariant)
        }

        Spacer(Modifier.height(RafeeqSpacing.md))
        if (showList) SectionTitle(LanesChrome.tr("تذاكرك"))

        if (!showList) {
            // nothing below an open thread
        } else if (load == null) {
            RfCard { MutedText(LanesChrome.tr("جاري تحميل سجل المحادثات…")) }
        } else if (load is TicketLoad.Failed) {
            RfCard {
                Text((load as TicketLoad.Failed).message, fontSize = RafeeqType.caption, color = scheme.error)
                Spacer(Modifier.height(6.dp))
                TextButton(onClick = { revision++ }) { Text(LanesChrome.tr("حاول تاني"), fontSize = RafeeqType.caption, fontWeight = FontWeight.Bold) }
            }
        } else if (tickets.isEmpty()) {
            RfCard {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(LanesChrome.tr("لسه مفيش محادثات."), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = scheme.onSurface)
                    Spacer(Modifier.height(RafeeqSpacing.xs))
                    MutedText(LanesChrome.tr("اضغط «رسالة جديدة» وابعتلنا أي حاجة على بالك."))
                }
            }
        } else {
            for (t in tickets) {
                RfCard(Modifier.clickable { sel = t.id; newOpen = false; replyNote = "" }) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                TicketRules.heading("suggestion", t.kind, t.kind),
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
        Spacer(Modifier.height(96.dp)) // clear of the floating R button
    }
    if (onBack != null) ScreenScaffold(LanesChrome.tr("تواصل معانا"), onBack = onBack) { body() }
    else Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(RafeeqSpacing.lg)) { body() }
}

/** The badge vocabulary. A local ticket gets its own state, because nothing has reached the team yet. */
@Composable
fun StatusBadge(t: LocalTicket) {
    val p = LocalRafeeq.current
    val meta = if (t.localOnly) null else TicketRules.statusMeta(t.status)
    // An unknown server status must not crash the badge; it reads as itself, neutrally.
    val label = if (t.localOnly) LanesChrome.tr("محفوظة على الجهاز") else LanesChrome.tr(meta?.label ?: t.status)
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
        Modifier.background(bg, RoundedCornerShape(10.dp)).padding(horizontal = RafeeqSpacing.sm, vertical = 3.dp)
    ) {
        Text(label, fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), fontWeight = FontWeight.Bold, color = tone, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
