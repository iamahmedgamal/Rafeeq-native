package eg.rafeeq.app.assistant.ui

import eg.rafeeq.app.ui.kit.RfTextAction
import eg.rafeeq.app.i18n.ProductsSearchAssistantChrome

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.*
import androidx.compose.runtime.*
import eg.rafeeq.app.product.Everyday
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.assistant.*
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.ui.ltr
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.failure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import eg.rafeeq.app.ui.theme.RafeeqSpacing
import eg.rafeeq.app.ui.theme.RafeeqType
import eg.rafeeq.app.ui.theme.action
import eg.rafeeq.app.ui.theme.dividerLine
import eg.rafeeq.app.ui.theme.failureBorder
import eg.rafeeq.app.ui.theme.failureSurface
import eg.rafeeq.app.ui.theme.failureText
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.onCardText
import eg.rafeeq.app.ui.theme.RafeeqRadius

/** The /api/ai calls. The live OkHttp implementation (with the Firebase ID token) is added with sign-in. null from ask() means the body was not JSON; it throws on network failure and is cancelled on timeout. */
interface AiBackend {
    suspend fun ask(question: String, conversationId: String, history: List<Pair<String, String>>): AiReply?
    /** True when the stored conversations were really removed (21 Dec, Muse: the screen cleared its list and
     *  said nothing about a failed server delete). */
    suspend fun deleteConversations(): Boolean = true
    suspend fun reportAnswer(reason: String, answer: String): Boolean = false
}
/** Default until live wiring exists: every ask fails like a dead network. */
object OfflineAi : AiBackend { override suspend fun ask(question: String, conversationId: String, history: List<Pair<String, String>>): AiReply? = throw java.io.IOException("offline") }

/**
 * Port of the AiAssistant.jsx panel (the sheet, not the floating entry button, which Home owns).
 * Test seams: startView, startMessages, startChats.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AskRafeeqSheet(
    services: AppServices, backend: AiBackend, data: AssistantData, health: Boolean,
    onClose: () -> Unit, startHistory: Boolean = false, startMessages: List<ChatMsg>? = null, startChats: List<SavedChat>? = null, startBusy: Boolean = false,
    openService: ((String) -> Unit)? = null, allowExpenses: Boolean = true,
) {
    val dark = LocalIsDark.current; val p = LocalRafeeq.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val welcome = remember(health) { AssistantChat.welcome(health) }
    var view by remember { mutableStateOf(if (startHistory) "history" else "chat") }
    var q by rememberSaveable { mutableStateOf("") }
    var busy by remember { mutableStateOf(startBusy) }
    var deleting by remember { mutableStateOf(false) }
    val locked = busy || deleting
    var meta by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var chats by remember { mutableStateOf(startChats ?: AssistantChat.load(services.store)) }
    var chatId by remember { mutableStateOf("c" + System.currentTimeMillis().toString(36) + (1..5).map { "abcdefghijklmnopqrstuvwxyz0123456789".random() }.joinToString("")) }
    var messages by remember { mutableStateOf(startMessages ?: listOf(welcome)) }
    var copied by rememberSaveable { mutableStateOf(-1) }
    var reportIdx by rememberSaveable { mutableStateOf(-1) }
    var reported by remember { mutableStateOf(mapOf<Int, String>()) }
    var confirmDelete by rememberSaveable { mutableStateOf(false) }
    var saveFailed by remember { mutableStateOf(false) }
    var deleteNote by remember { mutableStateOf("") }
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, busy, view) { if (view == "chat" && messages.isNotEmpty()) listState.scrollToItem(messages.size - 1) }

    val owner = services.auth.user?.uid
    var pending by remember(owner) { mutableStateOf<eg.rafeeq.app.product.EntryDraft?>(null) }
    var pendingReminder by remember(owner) { mutableStateOf<eg.rafeeq.app.assistant.ReminderDraft.Draft?>(null) }
    var receipt by remember(owner) { mutableStateOf("") }
    pending?.let { draft ->
        eg.rafeeq.app.product.ExpenseReview(services, draft, { pending = null }) { day ->
            if (pending == draft) {
                pending = null
                val ok = allowExpenses && eg.rafeeq.app.product.saveDraft(services, owner, draft, day)
                receipt = if (ok) Everyday.saved else Everyday.failed
                if (ok) q = ""
            }
        }
    }

    pendingReminder?.let { rem ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pendingReminder = null },
            title = { Text(ProductsSearchAssistantChrome.tr("تأكيد إضافة تذكير")) },
            text = {
                Text(
                    ProductsSearchAssistantChrome.tr("{title}\nالموعد: {date}", mapOf(
                        "title" to rem.title,
                        "date" to rem.dueDate.toString(),
                    ))
                )
            },
            confirmButton = {
                eg.rafeeq.app.ui.kit.RfAction(ProductsSearchAssistantChrome.tr("حفظ التذكير"), onClick = {
                    val ok = eg.rafeeq.app.assistant.ReminderDraft.saveToGoals(services, rem)
                    pendingReminder = null
                    receipt = ProductsSearchAssistantChrome.tr(if (ok) "اتحفظ التذكير في الأهداف." else "مقدرتش أحفظ التذكير دلوقتي.")
                    if (ok) q = ""
                }, family = eg.rafeeq.app.ui.kit.RfActionFamily.Primary, small = true)
            },
            dismissButton = {
                eg.rafeeq.app.ui.kit.RfAction(ProductsSearchAssistantChrome.tr("إلغاء"), onClick = { pendingReminder = null }, family = eg.rafeeq.app.ui.kit.RfActionFamily.Quiet, small = true)
            },
        )
    }

    fun ask(override: String? = null, retry: Boolean = false) {
        val query = AssistantGuidance.maskPrivateQuestion((override ?: q).trim())
        if (query.isEmpty() || busy || deleting) return
        receipt = ""
        if (!retry) Everyday.draft(query, explicit = true)?.let {
            if (allowExpenses) pending = it else receipt = Everyday.failed
            return
        }
        if (!retry) {
            val todayCairo = runCatching {
                java.time.LocalDate.parse(eg.rafeeq.app.expenses.ExpensesLog.cairoDateKey(services.clock()))
            }.getOrElse { java.time.LocalDate.now() }
            eg.rafeeq.app.assistant.ReminderDraft.parse(query, todayCairo)?.let {
                pendingReminder = it
                return
            }
        }
        val requestId = chatId
        view = "chat"
        q = ""
        val base = if (retry) messages.filter { !it.error } else messages + ChatMsg("user", query)
        messages = base; busy = true
        scope.launch {
            // Computed before the call and kept for the failure paths: a dead network
            // still answers from the saved guide instead of a bare error.
            val local = AssistantGuidance.localSmartAnswer(query, data, health, services.settings.lang)
            val guide = AssistantGuidance.serviceFor(query, data)
            val next = if (guide != null && openService != null && query.length <= 100) {
                base + ChatMsg("assistant", local, mode = "local")
            } else try {
                val reply = withTimeout(AssistantChat.CLIENT_TIMEOUT_MS) { backend.ask(query, requestId, AssistantChat.historyForServer(base.dropLast(1))) } ?: AiReply()
                if (requestId == chatId && reply.remaining != null && reply.limit != null) meta = reply.remaining to reply.limit
                AssistantChat.nextFromReply(base, reply, local)
            } catch (e: TimeoutCancellationException) { AssistantChat.nextFromFailure(base, query, true, local)
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) { AssistantChat.nextFromFailure(base, query, false, local) }
            busy = false
            val updated = AssistantChat.persistReply(chats, requestId, chatId, next, services.clock().toEpochMilli()) ?: return@launch
            messages = next
            chats = updated
            saveFailed = !AssistantChat.save(services.store, updated)
        }
    }
    fun selectChat(chat: SavedChat? = null) {
        chatId = chat?.id ?: java.util.UUID.randomUUID().toString().replace("-", "")
        messages = listOf(welcome) + chat?.messages.orEmpty()
        copied = -1; reported = emptyMap(); reportIdx = -1
        view = "chat"
    }

    val ink = p.onCardText
    val muted = p.mutedText
    // Distinct from the page behind it: a mint-wash frame (night2 in dark) around the
    // paper chat area, so the sheet reads as a sheet and not as the page itself.
    val sheetBg = if (dark) p.night2 else p.mintWash
    val line = if (dark) p.nightLine else p.line
    val sheetH = minOf(androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.76f, 600f).dp // h-[76dvh] max-h-[600px]
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    // The sheet is a real ModalBottomSheet: its own scrim (tap outside / swipe down /
    // back all dismiss through onClose) and top-only rounding. Callers must NOT wrap
    // this in a Dialog any more — the sheet brings its own window.
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = RafeeqRadius.sheet, topEnd = RafeeqRadius.sheet),
        containerColor = sheetBg,
        contentColor = ink,
        scrimColor = p.nile.copy(alpha = 0.55f),
        dragHandle = {
            Box(Modifier.padding(top = RafeeqSpacing.sm).size(width = 40.dp, height = 4.dp).background(p.dividerLine, CircleShape))
        },
        // Nav-bar clearance comes from the sheet window; the footer keeps imePadding only,
        // so the two never stack into a double gap.
        windowInsets = WindowInsets.navigationBars,
    ) {
        Column(Modifier.fillMaxWidth().height(sheetH)) {
            Row(Modifier.fillMaxWidth().padding(horizontal = RafeeqSpacing.lg, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                Box { RafeeqAvatar(38); Box(Modifier.align(Alignment.BottomEnd).size(12.dp).background(p.action, CircleShape).border(2.dp, sheetBg, CircleShape)) }
                Column(Modifier.weight(1f)) {
                    Text(ProductsSearchAssistantChrome.tr("رفيق"), fontSize = RafeeqType.title, fontWeight = FontWeight.Bold, color = if (dark) p.paper else p.nile, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    Text(if (busy) ProductsSearchAssistantChrome.tr("بيكتب…") else meta?.let { AssistantChat.remainingLine(it.first, it.second) } ?: ProductsSearchAssistantChrome.tr("اسأل عن ورقك ومشاويرك"), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = muted, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBtn(R.drawable.rf_history, ProductsSearchAssistantChrome.tr("المحادثات"), enabled = !locked) { if (!busy && !deleting) view = if (view == "history") "chat" else "history" }
                    IconBtn(R.drawable.rf_plus, ProductsSearchAssistantChrome.tr("محادثة جديدة"), enabled = !locked) { if (!busy && !deleting) selectChat() }
                    IconBtn(R.drawable.rf_x, ProductsSearchAssistantChrome.tr("إغلاق"), onClick = onClose)
                }
            }
            HorizontalDivider(color = line)
            if (saveFailed) {
                FlowRow(Modifier.fillMaxWidth().padding(horizontal = RafeeqSpacing.lg)) {
                    Text(ProductsSearchAssistantChrome.tr("ماقدرناش نتأكد إن المحادثات اتحفظت على الجهاز. جرّب الحفظ تاني."),
                        fontSize = RafeeqType.caption, color = p.failure)
                    RfTextAction(ProductsSearchAssistantChrome.tr("حاول تاني"), {
                        if (!busy && !deleting) saveFailed = !AssistantChat.save(services.store, chats)
                    }, enabled = !locked)
                }
            }
            if (view == "history") {
                Column(Modifier.weight(1f)) {
                    Row(Modifier.fillMaxWidth().padding(start = RafeeqSpacing.lg, end = RafeeqSpacing.lg, top = RafeeqSpacing.lg, bottom = RafeeqSpacing.xs), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(ProductsSearchAssistantChrome.tr("محادثاتك"), Modifier.weight(1f, fill = false), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = if (dark) p.paper else p.nile, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        if (chats.isNotEmpty() || deleteNote.isNotEmpty()) eg.rafeeq.app.ui.kit.RfAction(
                            text = ProductsSearchAssistantChrome.tr("مسح الكل"),
                            onClick = { if (!busy && !deleting) confirmDelete = true },
                            enabled = !locked,
                            loading = deleting,
                            family = eg.rafeeq.app.ui.kit.RfActionFamily.Danger,
                            small = true,
                            iconRes = R.drawable.rf_trash_2,
                        )
                    }
                    if (deleteNote.isNotEmpty()) Text(deleteNote, Modifier.fillMaxWidth().padding(horizontal = RafeeqSpacing.lg, vertical = RafeeqSpacing.xs), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.danger)
                    if (chats.isEmpty()) Column(Modifier.fillMaxWidth().padding(horizontal = RafeeqSpacing.lg, vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                        Box(Modifier.size(44.dp).background(if (dark) p.night else p.paper, RoundedCornerShape(RafeeqRadius.row)), contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.rf_history), null, Modifier.size(20.dp), tint = if (dark) p.mint else p.brand) }
                        Text(ProductsSearchAssistantChrome.tr("لسه مفيش محادثات محفوظة."), fontSize = RafeeqType.body, fontWeight = FontWeight.Bold, color = if (dark) p.paper else p.nile)
                    } else LazyColumn(Modifier.weight(1f, fill = false)) {
                        itemsIndexed(chats) { _, c ->
                            Column(Modifier.fillMaxWidth().clickable(enabled = !locked) { if (!busy && !deleting) selectChat(c) }.padding(horizontal = RafeeqSpacing.lg, vertical = RafeeqSpacing.md)) {
                                Text(c.title.ifEmpty { ProductsSearchAssistantChrome.tr("محادثة") }, fontSize = RafeeqType.body, fontWeight = FontWeight.SemiBold, color = if (dark) p.paper else p.nile, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                Text(ltr(DmyTime.format(c.updatedAt)) + " · " + ProductsSearchAssistantChrome.tr("{n} رسالة", mapOf("n" to ltr("${c.messages.size}"))), Modifier.padding(top = 2.dp), fontSize = RafeeqType.caption, color = muted, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                            }
                            HorizontalDivider(Modifier.padding(horizontal = RafeeqSpacing.lg), color = line)
                        }
                    }
                    if (!saveFailed) Text(ProductsSearchAssistantChrome.tr("المحادثات بتتحفظ على جهازك. لو داخل بحساب جوجل بتتحفظ كمان في حسابك عشان تكمّل بعدين، وتقدر تمسحها في أي وقت."), Modifier.padding(start = RafeeqSpacing.lg, end = RafeeqSpacing.lg, top = RafeeqSpacing.sm, bottom = 20.dp), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = p.mutedText)
                }
            } else {
                LazyColumn(Modifier.weight(1f).fillMaxWidth().background(if (dark) p.night else p.paper), state = listState, contentPadding = PaddingValues(horizontal = 14.dp, vertical = RafeeqSpacing.lg), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.md)) {
                    itemsIndexed(messages) { idx, m ->
                        if (m.role == "user") Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Box(Modifier.fillMaxWidth(0.82f).wrapContentWidth(Alignment.End).background(p.brand, RoundedCornerShape(topStart = RafeeqRadius.card, topEnd = RafeeqRadius.card, bottomStart = RafeeqRadius.card, bottomEnd = RafeeqRadius.small)).padding(horizontal = 14.dp, vertical = 10.dp)) { Text(m.text, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), color = p.paper) }
                        } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                            RafeeqAvatar(28)
                            Column(Modifier.fillMaxWidth(0.82f)) {
                                Surface(color = if (m.error) (if (dark) p.failureSurface.copy(alpha = 0.4f) else p.failureSurface) else (eg.rafeeq.app.ui.theme.rafeeqCard()),
                                    shape = RoundedCornerShape(topStart = RafeeqRadius.card, topEnd = RafeeqRadius.card, bottomStart = RafeeqRadius.small, bottomEnd = RafeeqRadius.card), border = if (m.error) BorderStroke(1.dp, p.failureBorder) else null) {
                                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                        Text(m.text, fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), color = if (m.error) (p.failureText) else ink)
                                        if (m.note != null) { HorizontalDivider(Modifier.padding(top = 6.dp), color = line); Text(m.note, Modifier.padding(top = 6.dp), fontSize = RafeeqType.caption, color = muted) }
                                    }
                                }
                                if (m.mode == "local" && openService != null) {
                                    messages.getOrNull(idx - 1)?.takeIf { it.role == "user" }?.let { prompt ->
                                        AssistantGuidance.serviceFor(prompt.text, data)?.let { row ->
                                            eg.rafeeq.app.ui.kit.RfAction(Everyday.openGuide, { onClose(); openService(row.id) })
                                        }
                                    }
                                }
                                if (!m.welcome) FlowRow(Modifier.padding(horizontal = RafeeqSpacing.xs, vertical = RafeeqSpacing.xs), horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.md), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                                    if (m.error) SmallAction(R.drawable.rf_prayer_rotate_cw, ProductsSearchAssistantChrome.tr("حاول تاني"), p.failure, bold = true) { ask(m.retryText, retry = true) }
                                    else SmallAction(if (copied == idx) R.drawable.rf_check else R.drawable.rf_copy, if (copied == idx) ProductsSearchAssistantChrome.tr("اتنسخ") else ProductsSearchAssistantChrome.tr("نسخ"), p.mutedText) {
                                        val origin = chatId
                                        clipboard.setText(AnnotatedString(m.text)); copied = idx; scope.launch { delay(1500); if (origin == chatId && copied == idx) copied = -1 } }
                                    if (m.mode == "ai") {
                                        Text(ProductsSearchAssistantChrome.tr("رد آلي"), fontSize = RafeeqType.caption, color = p.mutedText, maxLines = 1, softWrap = false)
                                        if (reported[idx] == "sent") SmallAction(R.drawable.rf_check, ProductsSearchAssistantChrome.tr("اتبلّغ، شكرًا"), p.brand)
                                        // A failed report used to fall through to the same chips, so a send that never left
                                        // the phone looked like one that did. Say it did not, and offer the reasons again.
                                        else if (reported[idx] == "error") FlowRow(horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.xs)) {
                                            Text(ProductsSearchAssistantChrome.tr("البلاغ ما اتبعتش. جرّب تاني."), fontSize = RafeeqType.caption, color = p.failure, maxLines = 1, softWrap = false)
                                            Text(ProductsSearchAssistantChrome.tr("إبلاغ تاني"), Modifier.clickable { reported = reported + (idx to "") }.padding(vertical = RafeeqSpacing.md), fontSize = RafeeqType.caption, color = p.mutedText, maxLines = 1, softWrap = false)
                                        }
                                        // Report reasons wrap: four chips never fit one line at large fonts.
                                        else if (reportIdx == idx) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            AssistantChat.REPORT_REASONS.forEach { (k, label) ->
                                                Text(label, Modifier.clip(RoundedCornerShape(50)).border(1.dp, line, RoundedCornerShape(50)).clickable(enabled = reported[idx] != "busy") {
                                                    reported = reported + (idx to "busy")
                                                    val origin = chatId
                                                    scope.launch {
                                                        val ok = try { backend.reportAnswer(k, m.text.take(600)) } catch (e: Exception) { false }
                                                        if (origin == chatId) reported = reported + (idx to if (ok) "sent" else "error")
                                                    }
                                                }.padding(horizontal = RafeeqSpacing.sm, vertical = RafeeqSpacing.xs), fontSize = RafeeqType.caption, color = muted, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                                            }
                                        } else Text(ProductsSearchAssistantChrome.tr("إبلاغ عن الإجابة"), Modifier.clickable { reportIdx = idx }.padding(vertical = RafeeqSpacing.md), fontSize = RafeeqType.caption, color = p.mutedText, maxLines = 1, softWrap = false)
                                    }
                                }
                            }
                        }
                    }
                    if (busy) item { Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) { RafeeqAvatar(28); Box(Modifier.background(eg.rafeeq.app.ui.theme.rafeeqCard(), RoundedCornerShape(RafeeqRadius.card)).padding(horizontal = RafeeqSpacing.lg, vertical = RafeeqSpacing.md)) { Text("•••", color = muted, fontSize = RafeeqType.body) } } }
                    if (messages.size <= 1 && !busy) item {
                        FlowRowCompat { AssistantChat.CHIPS.forEach { chip ->
                            Text(ProductsSearchAssistantChrome.tr(chip), Modifier.clip(RoundedCornerShape(50)).background(eg.rafeeq.app.ui.theme.rafeeqCard()).border(1.dp, line, RoundedCornerShape(50)).clickable { ask(chip) }.padding(horizontal = 14.dp, vertical = 14.dp), fontSize = RafeeqType.body, fontWeight = FontWeight.SemiBold, color = p.onCardText, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                        } }
                    }
                }
            }
            HorizontalDivider(color = line)
            Column(Modifier.fillMaxWidth().background(sheetBg).imePadding().padding(start = RafeeqSpacing.md, end = RafeeqSpacing.md, top = 10.dp, bottom = 10.dp)) {
                Text(ProductsSearchAssistantChrome.tr("الردود دي مولّدة آليًا وممكن تغلط. اتأكد من الجهة نفسها قبل ما تعتمد عليها."), Modifier.padding(horizontal = RafeeqSpacing.xs, vertical = 0.dp).padding(bottom = 6.dp), fontSize = RafeeqType.caption, lineHeight = RafeeqType.lineHeight(RafeeqType.caption), color = muted)
                if (receipt.isNotBlank()) Text(receipt, color = ink, fontSize = RafeeqType.caption)
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) {
                    Box(Modifier.weight(1f).heightIn(min = 42.dp).background(if (dark) p.night else p.paper, RoundedCornerShape(RafeeqRadius.sheet)).border(1.dp, line, RoundedCornerShape(RafeeqRadius.sheet)).padding(horizontal = RafeeqSpacing.lg, vertical = 10.dp), contentAlignment = Alignment.CenterStart) {
                        BasicTextField(q, { if (it.length <= 400) { q = it; receipt = "" } }, Modifier.fillMaxWidth(), textStyle = TextStyle(fontSize = RafeeqType.body, lineHeight = RafeeqType.lineHeight(RafeeqType.body), color = if (dark) p.paper else p.ink), cursorBrush = SolidColor(p.brand), maxLines = 4)
                        if (q.isEmpty()) Text(ProductsSearchAssistantChrome.tr("اكتب سؤالك"), fontSize = RafeeqType.body, color = muted)
                    }
                    val can = !locked && q.isNotBlank()
                    // 48dp touch target around the 42dp visual circle.
                    Box(Modifier.size(48.dp).clickable(enabled = can) { ask() }, contentAlignment = Alignment.Center) {
                        Box(Modifier.size(42.dp).clip(CircleShape).background(p.brand.copy(alpha = if (can) 1f else 0.4f)), contentAlignment = Alignment.Center) {
                            Icon(painterResource(R.drawable.rf_community_send), ProductsSearchAssistantChrome.tr("إرسال"), Modifier.size(16.dp).then(Modifier.graphicsMirror()), tint = p.paper)
                        }
                    }
                }
                Text(ProductsSearchAssistantChrome.tr("المحادثات بتتحفظ لتحسين رفيق. متكتبش الرقم القومي أو أي بيانات خاصة."), Modifier.fillMaxWidth().padding(top = 6.dp), fontSize = RafeeqType.caption, color = muted, textAlign = TextAlign.Center)
            }
        }
    }
    // The app's own confirm, not Material's (main, 22 Dec): one dialog shape across the app.
    eg.rafeeq.app.ui.kit.ConfirmModal(
        open = confirmDelete,
        message = ProductsSearchAssistantChrome.tr("تمسح كل المحادثات المحفوظة؟"),
        confirmText = ProductsSearchAssistantChrome.tr("تمام"),
        cancelText = ProductsSearchAssistantChrome.tr("إلغاء"),
        danger = true,
        onCancel = { confirmDelete = false },
        onConfirm = {
            confirmDelete = false
            if (!busy && !deleting) {
                deleting = true
                scope.launch {
                    try {
                        val serverGone = try {
                            withTimeout(AssistantChat.CLIENT_TIMEOUT_MS) { backend.deleteConversations() }
                        } catch (_: TimeoutCancellationException) { false }
                          catch (cancelled: CancellationException) { throw cancelled }
                          catch (_: Exception) { false }
                        val localGone = AssistantChat.clearLocal(services.store)
                        if (localGone) {
                            saveFailed = false
                            chats = emptyList()
                            selectChat()
                            q = ""
                        }
                        deleteNote = when {
                            !localGone -> ProductsSearchAssistantChrome.tr("ماقدرناش نتأكد إن المحادثات اتمسحت من الجهاز. جرّب تاني.")
                            !serverGone -> ProductsSearchAssistantChrome.tr("المحادثات اتمسحت من الجهاز. عشان تتأكد إن مسحها من حسابك اكتمل، اضغط «مسح الكل» تاني.")
                            else -> ""
                        }
                        if (deleteNote.isNotEmpty()) view = "history"
                    } finally {
                        deleting = false
                    }
                }
            }
        },
    )
}

@Composable private fun IconBtn(res: Int, label: String, enabled: Boolean = true, onClick: () -> Unit) =
    eg.rafeeq.app.ui.kit.RfAction(text = label, onClick = onClick, enabled = enabled, family = eg.rafeeq.app.ui.kit.RfActionFamily.Quiet, iconOnly = true, iconRes = res)
@Composable private fun SmallAction(res: Int, label: String, tint: Color, bold: Boolean = false, onClick: (() -> Unit)? = null) {
    // «اتبلّغ، شكرًا» is the outcome of a report, not a control: with no action behind it the chip is drawn
    // without a touch target, instead of clickable with an empty handler that answers a press with nothing.
    Row((if (onClick != null) Modifier.clickable(onClick = onClick).heightIn(min = 48.dp) else Modifier.heightIn(min = 32.dp)), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(res), null, Modifier.size(12.dp), tint = tint); Spacer(Modifier.width(RafeeqSpacing.xs)); Text(label, fontSize = RafeeqType.caption, color = tint, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
    }
}
@Composable private fun RafeeqAvatar(size: Int) {
    Image(painterResource(R.drawable.ic_rafeeq_logo), null, Modifier.size(size.dp).clip(CircleShape))
}
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun FlowRowCompat(content: @Composable () -> Unit) { FlowRow(Modifier.fillMaxWidth().padding(top = RafeeqSpacing.xs), horizontalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm), verticalArrangement = Arrangement.spacedBy(RafeeqSpacing.sm)) { content() } }
/** The send arrow mirrors in RTL (legacy: -scale-x-100). */
private fun Modifier.graphicsMirror(): Modifier = this.then(Modifier.graphicsLayer(scaleX = -1f))
