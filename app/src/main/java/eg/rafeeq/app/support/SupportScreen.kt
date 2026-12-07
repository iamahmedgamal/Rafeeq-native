package eg.rafeeq.app.support

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.ui.kit.MutedText
import eg.rafeeq.app.ui.kit.RfCard
import eg.rafeeq.app.ui.kit.SectionTitle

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
    var load by remember { mutableStateOf<TicketLoad?>(null) }
    var revision by remember { mutableStateOf(0) }
    LaunchedEffect(ticketSource, revision) { load = null; load = ticketSource.load() }
    val tickets = (load as? TicketLoad.Loaded)?.items.orEmpty()
    var newOpen by remember { mutableStateOf(startNew) }
    var kind by remember { mutableStateOf(TicketRules.DEFAULT_KIND) }
    var name by remember { mutableStateOf(services.auth.user?.name.orEmpty()) }
    var email by remember { mutableStateOf(services.auth.user?.email.orEmpty()) }
    var text by remember { mutableStateOf("") }
    var error by remember {
        mutableStateOf(if (startSubmitted) TicketRules.validate(name, email, text).orEmpty() else "")
    }
    var savedNote by remember { mutableStateOf("") }
    var kindMenu by remember { mutableStateOf(false) }
    var sel by remember { mutableStateOf(startTicket) }
    var draft by remember { mutableStateOf("") }
    var replyNote by remember { mutableStateOf("") }
    val scope = rememberCoroutineScope()
    val scheme = MaterialTheme.colorScheme
    val ctx = androidx.compose.ui.platform.LocalContext.current

    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp)) {
        if (onBack != null) {
            TextButton(onClick = onBack) { Text("رجوع", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
            Spacer(Modifier.height(4.dp))
        }
        RfCard {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("تواصل معانا", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = scheme.onSurface)
                    MutedText("اقتراح، مشكلة، أو سؤال؟ ابعت وهنرد عليك هنا في المحادثة.")
                }
                Spacer(Modifier.width(8.dp))
                Button(onClick = { newOpen = !newOpen; error = ""; savedNote = "" }, shape = RoundedCornerShape(12.dp)) {
                    Text(if (newOpen) "إلغاء" else "رسالة جديدة", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        val cur = tickets.firstOrNull { it.id == sel }
        if (cur != null) {
            Spacer(Modifier.height(10.dp))
            RfCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    TextButton(onClick = { sel = null; draft = ""; replyNote = "" }) { Text("رجوع", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    Spacer(Modifier.weight(1f))
                    Text(TicketRules.heading("suggestion", cur.kind, cur.kind), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = scheme.onSurface)
                    Spacer(Modifier.width(8.dp))
                    StatusBadge(cur)
                }
                Spacer(Modifier.height(6.dp))
                val messages = listOf(ThreadMessage("user", cur.text, cur.tsMs, cur.localOnly)) + cur.thread
                for (m in messages) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = if (m.by == "staff") Arrangement.Start else Arrangement.End) {
                        Column(horizontalAlignment = if (m.by == "staff") Alignment.Start else Alignment.End) {
                            Box(
                                Modifier.background(
                                    if (m.by == "staff") scheme.surfaceVariant else scheme.primary,
                                    RoundedCornerShape(14.dp)
                                ).padding(horizontal = 10.dp, vertical = 7.dp)
                            ) {
                                Text(m.text, fontSize = 13.sp, color = if (m.by == "staff") scheme.onSurface else scheme.onPrimary)
                            }
                            Text(if (m.by == "staff") "فريق رفيق" else "أنت", fontSize = 10.sp, color = scheme.onSurfaceVariant)
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (!TicketRules.canReply(cur.status)) {
                    MutedText(TicketRules.CLOSED_NOTE)
                } else {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = draft, onValueChange = { if (it.length <= 900) draft = it }, singleLine = true,
                            placeholder = { Text("اكتب رسالتك...", fontSize = 13.sp) },
                            modifier = Modifier.weight(1f), textStyle = LocalTextStyle.current.copy(fontSize = 13.sp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Button(
                            onClick = {
                                if (draft.isNotBlank()) scope.launch {
                                    load = ticketSource.reply(cur.id, draft, services.clock().toEpochMilli())
                                    draft = ""
                                    replyNote = if (ticketSource.sends) TicketRules.SENT_NOTE else TicketRules.LOCAL_NOTE
                                }
                            },
                            enabled = draft.isNotBlank(), shape = RoundedCornerShape(12.dp)
                        ) { Text("إرسال", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                    }
                    if (replyNote.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        MutedText(replyNote)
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
                        modifier = Modifier.fillMaxWidth().menuAnchor(), textStyle = LocalTextStyle.current.copy(fontSize = 13.sp)
                    )
                    ExposedDropdownMenu(expanded = kindMenu, onDismissRequest = { kindMenu = false }) {
                        TicketRules.KINDS.forEach { k ->
                            DropdownMenuItem(text = { Text(k, fontSize = 13.sp) }, onClick = { kindMenu = false; kind = k })
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = name, onValueChange = { name = it }, singleLine = true,
                    placeholder = { Text("اسمك", fontSize = 13.sp) },
                    modifier = Modifier.fillMaxWidth(), textStyle = LocalTextStyle.current.copy(fontSize = 13.sp)
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = email, onValueChange = { email = it }, singleLine = true,
                    placeholder = { Text("البريد الإلكتروني", fontSize = 13.sp) },
                    modifier = Modifier.fillMaxWidth(), textStyle = LocalTextStyle.current.copy(fontSize = 13.sp, textDirection = androidx.compose.ui.text.style.TextDirection.Ltr)
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = text, onValueChange = { if (it.length <= 900) text = it }, minLines = 4,
                    placeholder = { Text("اكتب رسالتك...", fontSize = 13.sp) },
                    modifier = Modifier.fillMaxWidth(), textStyle = LocalTextStyle.current.copy(fontSize = 13.sp)
                )
                Spacer(Modifier.height(10.dp))
                if (error.isNotEmpty()) {
                    Text(error, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = scheme.error)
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
                            scope.launch {
                                load = ticketSource.create(t, services.auth.user?.uid, DeviceMetaReader.read(ctx, appVersion, buildNo))
                                text = ""
                                newOpen = false
                                savedNote = if (ticketSource.sends) TicketRules.SENT_NOTE else TicketRules.LOCAL_NOTE
                            }
                        }
                    },
                    shape = RoundedCornerShape(12.dp)
                ) { Text("إرسال", fontSize = 13.sp, fontWeight = FontWeight.Bold) }
            }
        }

        if (showList && savedNote.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(savedNote, fontSize = 12.sp, color = scheme.onSurfaceVariant)
        }

        Spacer(Modifier.height(12.dp))
        if (showList) SectionTitle("تذاكرك")

        if (!showList) {
            // nothing below an open thread
        } else if (load == null) {
            RfCard { MutedText("جاري تحميل سجل المحادثات…") }
        } else if (load is TicketLoad.Failed) {
            RfCard {
                Text((load as TicketLoad.Failed).message, fontSize = 12.sp, color = scheme.error)
                Spacer(Modifier.height(6.dp))
                TextButton(onClick = { revision++ }) { Text("حاول تاني", fontSize = 12.sp, fontWeight = FontWeight.Bold) }
            }
        } else if (tickets.isEmpty()) {
            RfCard {
                Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("لسه مفيش محادثات.", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = scheme.onSurface)
                    Spacer(Modifier.height(4.dp))
                    MutedText("اضغط «رسالة جديدة» وابعتلنا أي حاجة على بالك.")
                }
            }
        } else {
            for (t in tickets) {
                RfCard(Modifier.clickable { sel = t.id; newOpen = false; replyNote = "" }) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                TicketRules.heading("suggestion", t.kind, t.kind),
                                fontSize = 13.sp, fontWeight = FontWeight.Bold, color = scheme.onSurface
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                t.text, fontSize = 12.sp, color = scheme.onSurfaceVariant,
                                maxLines = 1, overflow = TextOverflow.Ellipsis
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        StatusBadge(t)
                    }
                }
            }
        }
    }
}

/** The badge vocabulary. A local ticket gets its own state, because nothing has reached the team yet. */
@Composable
fun StatusBadge(t: LocalTicket) {
    val meta = if (t.localOnly) null else TicketRules.statusMeta(t.status)
    val label = if (t.localOnly) "محفوظة على الجهاز" else meta!!.label
    val tone = when (if (t.localOnly) TicketTone.NEUTRAL else meta!!.tone) {
        TicketTone.GOLD -> Color(0xFFB45309)
        TicketTone.EMERALD -> Color(0xFF047857)
        TicketTone.NEUTRAL -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val bg = when (if (t.localOnly) TicketTone.NEUTRAL else meta!!.tone) {
        TicketTone.GOLD -> Color(0x1FB45309)
        TicketTone.EMERALD -> Color(0x1F047857)
        TicketTone.NEUTRAL -> MaterialTheme.colorScheme.surfaceVariant
    }
    Box(
        Modifier.background(bg, RoundedCornerShape(10.dp)).padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = tone)
    }
}
