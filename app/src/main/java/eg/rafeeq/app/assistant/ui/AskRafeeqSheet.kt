package eg.rafeeq.app.assistant.ui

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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.R
import eg.rafeeq.app.assistant.*
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import eg.rafeeq.app.ui.theme.failure
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout

/** The /api/ai calls. The live OkHttp implementation (with the Firebase ID token) is added with sign-in. null from ask() means the body was not JSON; it throws on network failure and is cancelled on timeout. */
interface AiBackend {
    suspend fun ask(question: String, conversationId: String, history: List<Pair<String, String>>): AiReply?
    suspend fun deleteConversations() {}
    suspend fun reportAnswer(reason: String, answer: String): Boolean = false
}
/** Default until live wiring exists: every ask fails like a dead network. */
object OfflineAi : AiBackend { override suspend fun ask(question: String, conversationId: String, history: List<Pair<String, String>>): AiReply? = throw java.io.IOException("offline") }

/**
 * Port of the AiAssistant.jsx panel (the sheet, not the floating entry button, which Home owns).
 * Test seams: startView, startMessages, startChats.
 */
@Composable
fun AskRafeeqSheet(
    services: AppServices, backend: AiBackend, data: AssistantData, health: Boolean,
    onClose: () -> Unit, startHistory: Boolean = false, startMessages: List<ChatMsg>? = null, startChats: List<SavedChat>? = null, startBusy: Boolean = false,
) {
    val dark = LocalIsDark.current; val p = LocalRafeeq.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val welcome = remember(health) { AssistantChat.welcome(health) }
    var view by remember { mutableStateOf(if (startHistory) "history" else "chat") }
    var q by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(startBusy) }
    var meta by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var chats by remember { mutableStateOf(startChats ?: AssistantChat.load(services.store)) }
    var chatId by remember { mutableStateOf("c" + System.currentTimeMillis().toString(36) + (1..5).map { "abcdefghijklmnopqrstuvwxyz0123456789".random() }.joinToString("")) }
    var messages by remember { mutableStateOf(startMessages ?: listOf(welcome)) }
    var copied by remember { mutableStateOf(-1) }
    var reportIdx by remember { mutableStateOf(-1) }
    var reported by remember { mutableStateOf(mapOf<Int, String>()) }
    var confirmDelete by remember { mutableStateOf(false) }
    val listState = rememberLazyListState()
    LaunchedEffect(messages.size, busy, view) { if (view == "chat" && messages.isNotEmpty()) listState.scrollToItem(messages.size - 1) }

    fun ask(override: String? = null, retry: Boolean = false) {
        val query = AssistantGuidance.maskPrivateQuestion((override ?: q).trim())
        if (query.isEmpty() || busy) return
        q = ""
        val base = if (retry) messages.filter { !it.error } else messages + ChatMsg("user", query)
        messages = base; busy = true
        scope.launch {
            val next = try {
                val local = AssistantGuidance.localSmartAnswer(query, data, health)
                val reply = withTimeout(AssistantChat.CLIENT_TIMEOUT_MS) { backend.ask(query, chatId, AssistantChat.historyForServer(base.dropLast(1))) } ?: AiReply()
                if (reply.remaining != null && reply.limit != null) meta = reply.remaining to reply.limit
                AssistantChat.nextFromReply(base, reply, local)
            } catch (e: TimeoutCancellationException) { AssistantChat.nextFromFailure(base, query, true)
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) { AssistantChat.nextFromFailure(base, query, false) }
            busy = false; messages = next
            chats = AssistantChat.persist(chats, chatId, next, services.clock().toEpochMilli()).also { AssistantChat.save(services.store, it) }
        }
    }
    fun startNew() { chatId = "c" + System.currentTimeMillis().toString(36); messages = listOf(welcome); view = "chat" }

    val ink = if (dark) Color(0xFFF1F5F9) else p.ink
    val muted = if (dark) Color(0xFF94A3B8) else Color(0xFF475569)
    val sheetBg = if (dark) p.night2 else Color.White
    val line = if (dark) p.nightLine else p.line
    val sheetH = minOf(androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp * 0.76f, 600f).dp // h-[76dvh] max-h-[600px]
    Surface(Modifier.fillMaxWidth().height(sheetH), color = sheetBg, shape = RoundedCornerShape(28.dp), border = BorderStroke(1.dp, line.copy(alpha = 0.8f)), shadowElevation = 16.dp) {
        Column(Modifier.fillMaxSize()) {
            Box(Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp).size(width = 40.dp, height = 4.dp).background(if (dark) p.nightLine else Color(0xFFE2E8F0), CircleShape))
            Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box { RafeeqAvatar(38); Box(Modifier.align(Alignment.BottomEnd).size(12.dp).background(Color(0xFF10B981), CircleShape).border(2.dp, sheetBg, CircleShape)) }
                Column(Modifier.weight(1f)) {
                    Text("رفيق", fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (dark) Color.White else p.nile, maxLines = 1)
                    Text(if (busy) "بيكتب…" else meta?.let { AssistantChat.remainingLine(it.first, it.second) } ?: "المساعد الذكي", fontSize = 12.sp, color = muted, maxLines = 1)
                }
                IconBtn(R.drawable.lucide_history, "المحادثات") { view = if (view == "history") "chat" else "history" }
                IconBtn(R.drawable.lucide_plus, "محادثة جديدة") { startNew() }
                IconBtn(R.drawable.lucide_x, "إغلاق", onClick = onClose)
            }
            HorizontalDivider(color = line)
            if (view == "history") {
                Column(Modifier.weight(1f)) {
                    Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text("محادثاتك", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (dark) Color.White else p.nile)
                        if (chats.isNotEmpty()) TextButton(onClick = { confirmDelete = true }, Modifier.heightIn(min = 44.dp)) {
                            Icon(painterResource(R.drawable.lucide_trash_2), null, Modifier.size(13.dp), tint = p.danger); Spacer(Modifier.width(4.dp))
                            Text("مسح الكل", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = p.danger)
                        }
                    }
                    if (chats.isEmpty()) Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(44.dp).background(if (dark) p.night else p.paper, RoundedCornerShape(16.dp)), contentAlignment = Alignment.Center) { Icon(painterResource(R.drawable.lucide_history), null, Modifier.size(20.dp), tint = if (dark) p.mint else p.brand) }
                        Text("لسه مفيش محادثات محفوظة.", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (dark) Color.White else p.nile)
                        Text("أي سؤال بتسأله هنا بيتحفظ عشان ترجعله بعدين.", fontSize = 12.sp, lineHeight = 20.sp, color = muted, textAlign = TextAlign.Center)
                    } else LazyColumn(Modifier.weight(1f, fill = false)) {
                        itemsIndexed(chats) { _, c ->
                            Column(Modifier.fillMaxWidth().clickable { chatId = c.id; messages = listOf(welcome) + c.messages; view = "chat" }.padding(horizontal = 16.dp, vertical = 12.dp)) {
                                Text(c.title.ifEmpty { "محادثة" }, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (dark) Color.White else p.nile, maxLines = 1)
                                Text("${DmyTime.format(c.updatedAt)} · ${c.messages.size} رسالة", Modifier.padding(top = 2.dp), fontSize = 12.sp, color = muted)
                            }
                            HorizontalDivider(color = line)
                        }
                    }
                    Text("المحادثات بتتحفظ على جهازك. لو داخل بحساب جوجل بتتحفظ كمان في حسابك عشان تكمّل بعدين، وتقدر تمسحها في أي وقت.", Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp), fontSize = 12.sp, lineHeight = 20.sp, color = Color(0xFF94A3B8))
                }
            } else {
                LazyColumn(Modifier.weight(1f).fillMaxWidth().background(if (dark) p.night else p.paper), state = listState, contentPadding = PaddingValues(horizontal = 14.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    itemsIndexed(messages) { idx, m ->
                        if (m.role == "user") Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            Box(Modifier.fillMaxWidth(0.82f).wrapContentWidth(Alignment.End).background(p.brand, RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp)).padding(horizontal = 14.dp, vertical = 10.dp)) { Text(m.text, fontSize = 14.sp, lineHeight = 24.sp, color = Color.White) }
                        } else Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            RafeeqAvatar(28)
                            Column(Modifier.fillMaxWidth(0.82f)) {
                                Surface(color = if (m.error) (if (dark) Color(0xFF4C0519).copy(alpha = 0.4f) else Color(0xFFFFF1F2)) else (if (dark) p.night2 else Color.White),
                                    shape = RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 20.dp), border = if (m.error) BorderStroke(1.dp, if (dark) Color(0xFF881337) else Color(0xFFFECDD3)) else null) {
                                    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
                                        Text(m.text, fontSize = 14.sp, lineHeight = 24.sp, color = if (m.error) (if (dark) Color(0xFFFECDD3) else Color(0xFF881337)) else ink)
                                        if (m.note != null) { HorizontalDivider(Modifier.padding(top = 6.dp), color = line); Text(m.note, Modifier.padding(top = 6.dp), fontSize = 12.sp, color = muted) }
                                    }
                                }
                                if (!m.welcome) Row(Modifier.padding(horizontal = 4.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    if (m.error) SmallAction(R.drawable.lucide_rotate_cw, "حاول تاني", p.failure, bold = true) { ask(m.retryText, retry = true) }
                                    else {
                                        SmallAction(if (copied == idx) R.drawable.lucide_check else R.drawable.lucide_copy, if (copied == idx) "اتنسخ" else "نسخ", Color(0xFF94A3B8)) {
                                            clipboard.setText(AnnotatedString(m.text)); copied = idx; scope.launch { delay(1500); if (copied == idx) copied = -1 } }
                                        // A saved answer from the Rafeeq directory can be wrong, and until now the only thing a
                                        // person could do with a wrong one was copy it. Retry re-asks the question that
                                        // produced it; the error case above keeps its own retry text.
                                        if (m.mode == "local") SmallAction(R.drawable.lucide_rotate_cw, "حاول تاني", p.failure, bold = true) {
                                            ask(m.retryText ?: messages.getOrNull(idx - 1)?.text, retry = true)
                                        }
                                    }
                                    // The report affordance follows the answer, not the model: a local answer is exactly
                                    // the kind a person can tell is wrong and nobody else can.
                                    if (m.mode == "ai" || m.mode == "local") {
                                        if (m.mode == "ai") Row(verticalAlignment = Alignment.CenterVertically) { Icon(painterResource(R.drawable.lucide_sparkles), null, Modifier.size(11.dp), tint = Color(0xFF94A3B8)); Spacer(Modifier.width(4.dp)); Text("إجابة ذكية", fontSize = 12.sp, color = Color(0xFF94A3B8)) }
                                        if (reported[idx] == "sent") SmallAction(R.drawable.lucide_check, "اتبلّغ، شكرًا", p.brand)
                                        // A failed report used to fall through to the same chips, so a send that never left
                                        // the phone looked like one that did. Say it did not, and offer the reasons again.
                                        else if (reported[idx] == "error") Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            Text("البلاغ ما اتبعتش. جرّب تاني.", fontSize = 12.sp, color = p.failure)
                                            Text("إبلاغ تاني", Modifier.clickable { reported = reported + (idx to "") }.padding(vertical = 12.dp), fontSize = 12.sp, color = Color(0xFF94A3B8))
                                        }
                                        else if (reportIdx == idx) Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            AssistantChat.REPORT_REASONS.forEach { (k, label) ->
                                                Text(label, Modifier.clip(RoundedCornerShape(50)).border(1.dp, line, RoundedCornerShape(50)).clickable(enabled = reported[idx] != "busy") {
                                                    reported = reported + (idx to "busy")
                                                    scope.launch { val ok = try { backend.reportAnswer(k, m.text.take(600)) } catch (e: Exception) { false }; reported = reported + (idx to if (ok) "sent" else "error") }
                                                }.padding(horizontal = 8.dp, vertical = 4.dp), fontSize = 12.sp, color = muted)
                                            }
                                        } else Text("إبلاغ عن الإجابة", Modifier.clickable { reportIdx = idx }.padding(vertical = 12.dp), fontSize = 12.sp, color = Color(0xFF94A3B8))
                                    }
                                }
                            }
                        }
                    }
                    if (busy) item { Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) { RafeeqAvatar(28); Box(Modifier.background(if (dark) p.night2 else Color.White, RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 12.dp)) { Text("•••", color = muted, fontSize = 14.sp) } } }
                    if (messages.size <= 1 && !busy) item {
                        FlowRowCompat { AssistantChat.CHIPS.forEach { chip ->
                            Text(chip, Modifier.clip(RoundedCornerShape(50)).background(if (dark) p.night2 else Color.White).border(1.dp, line, RoundedCornerShape(50)).clickable { ask(chip) }.padding(horizontal = 14.dp, vertical = 8.dp), fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (dark) Color(0xFFF1F5F9) else p.nile)
                        } }
                    }
                }
            }
            HorizontalDivider(color = line)
            Column(Modifier.fillMaxWidth().background(sheetBg).padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 10.dp)) {
                Text("إجابات المساعد الذكي مولّدة بالذكاء الاصطناعي، للإرشاد فقط وقد تكون غير دقيقة. مش بديل عن طبيب أو محامي.", Modifier.padding(horizontal = 4.dp, vertical = 0.dp).padding(bottom = 6.dp), fontSize = 12.sp, lineHeight = 16.sp, color = muted)
                Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.weight(1f).heightIn(min = 42.dp).background(if (dark) p.night else p.paper, RoundedCornerShape(21.dp)).border(1.dp, line, RoundedCornerShape(21.dp)).padding(horizontal = 16.dp, vertical = 10.dp), contentAlignment = Alignment.CenterStart) {
                        BasicTextField(q, { if (it.length <= 400) q = it }, Modifier.fillMaxWidth(), textStyle = TextStyle(fontSize = 14.sp, lineHeight = 24.sp, color = if (dark) Color.White else p.ink), cursorBrush = SolidColor(p.brand), maxLines = 4)
                        if (q.isEmpty()) Text("اكتب سؤالك", fontSize = 14.sp, color = muted)
                    }
                    val can = !busy && q.isNotBlank()
                    Box(Modifier.size(42.dp).clip(CircleShape).background(p.brand.copy(alpha = if (can) 1f else 0.4f)).clickable(enabled = can) { view = "chat"; ask() }, contentAlignment = Alignment.Center) {
                        Icon(painterResource(R.drawable.lucide_send), "إرسال", Modifier.size(17.dp).then(Modifier.graphicsMirror()), tint = Color.White)
                    }
                }
                Text("المحادثات بتتحفظ لتحسين رفيق. متكتبش الرقم القومي أو أي بيانات خاصة.", Modifier.fillMaxWidth().padding(top = 6.dp), fontSize = 12.sp, color = muted, textAlign = TextAlign.Center)
            }
        }
    }
    if (confirmDelete) AlertDialog(onDismissRequest = { confirmDelete = false }, text = { Text("تمسح كل المحادثات المحفوظة؟") },
        confirmButton = { TextButton(onClick = { confirmDelete = false; AssistantChat.save(services.store, emptyList()); chats = emptyList(); startNew(); scope.launch { try { backend.deleteConversations() } catch (_: Exception) {} } }) { Text("تمام") } },
        dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("إلغاء") } })
}

@Composable private fun IconBtn(res: Int, label: String, onClick: () -> Unit) {
    IconButton(onClick = onClick, Modifier.size(44.dp)) { Icon(painterResource(res), label, Modifier.size(19.dp)) }
}
@Composable private fun SmallAction(res: Int, label: String, tint: Color, bold: Boolean = false, onClick: (() -> Unit)? = null) {
    // «اتبلّغ، شكرًا» is the outcome of a report, not a control: with no action behind it the chip is drawn
    // without a touch target, instead of clickable with an empty handler that answers a press with nothing.
    Row((if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier).heightIn(min = 32.dp), verticalAlignment = Alignment.CenterVertically) {
        Icon(painterResource(res), null, Modifier.size(12.dp), tint = tint); Spacer(Modifier.width(4.dp)); Text(label, fontSize = 12.sp, color = tint, fontWeight = if (bold) FontWeight.SemiBold else FontWeight.Normal)
    }
}
@Composable private fun RafeeqAvatar(size: Int) {
    Image(painterResource(R.drawable.ic_rafeeq_logo), null, Modifier.size(size.dp).clip(CircleShape))
}
@OptIn(ExperimentalLayoutApi::class)
@Composable private fun FlowRowCompat(content: @Composable () -> Unit) { FlowRow(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() } }
/** The send arrow mirrors in RTL (legacy: -scale-x-100). */
private fun Modifier.graphicsMirror(): Modifier = this.then(Modifier.graphicsLayer(scaleX = -1f))
