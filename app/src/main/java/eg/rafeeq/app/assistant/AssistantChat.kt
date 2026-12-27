package eg.rafeeq.app.assistant

import eg.rafeeq.app.i18n.HomeProfileChrome
import eg.rafeeq.app.i18n.ProductsSearchAssistantChrome

import eg.rafeeq.app.expenses.Json
import eg.rafeeq.app.storage.KeyValueStore

/** One chat message, same fields the legacy stores in rfq_ai_chats_v1. role: user or assistant. mode: ai or local. */
data class ChatMsg(
    val role: String, val text: String, val mode: String? = null, val note: String? = null,
    val error: Boolean = false, val retryText: String? = null, val welcome: Boolean = false,
)
data class SavedChat(val id: String, val title: String, val updatedAt: Long, val messages: List<ChatMsg>)

/** The /api/ai reply fields the sheet reads. null body = the JSON did not parse (JS: {}). */
data class AiReply(val answer: String? = null, val reason: String? = null, val error: String? = null, val remaining: Int? = null, val limit: Int? = null)

/** Port of the non-visual parts of AiAssistant.jsx (history for the server, persistence, how a reply becomes the next message). Arabic only. */
object AssistantChat {
    const val CLIENT_TIMEOUT_MS = 25000L
    const val STORE_KEY = "rfq_ai_chats_v1"
    const val MAX_LOCAL_CHATS = 15
    fun welcome(health: Boolean) = ChatMsg("assistant",
        ProductsSearchAssistantChrome.tr("اسألني عن ورق حكومي، أو مشوار مترو أو مواصلات."),
        welcome = true)

    /** The last 12 user turns and AI answers as role/text pairs. No welcome text, no errors, no local answers. */
    fun historyForServer(messages: List<ChatMsg>): List<Pair<String, String>> =
        messages.filter { (it.role == "user" || (it.role == "assistant" && it.mode == "ai")) && it.text.isNotEmpty() }.takeLast(12).map { it.role to it.text }

    fun load(store: KeyValueStore): List<SavedChat> = try {
        (Json.asArray(Json.parse(store.get(STORE_KEY) ?: "[]")) ?: emptyList()).mapNotNull { row ->
            val c = Json.asObject(row) ?: return@mapNotNull null
            SavedChat(
                Json.string(c["id"]) ?: return@mapNotNull null, Json.string(c["title"]) ?: "", Json.number(c["updatedAt"])?.toLong() ?: 0L,
                (Json.asArray(c["messages"]) ?: emptyList()).mapNotNull { mm ->
                    val m = Json.asObject(mm) ?: return@mapNotNull null
                    ChatMsg(Json.string(m["role"]) ?: return@mapNotNull null, Json.string(m["text"]) ?: "", Json.string(m["mode"]), Json.string(m["note"]),
                        Json.bool(m["error"]) ?: false, Json.string(m["retryText"]))
                })
        }
    } catch (e: Exception) { emptyList() }

    fun save(store: KeyValueStore, list: List<SavedChat>): Boolean {
        return try {
            val encoded = Json.write(list.take(MAX_LOCAL_CHATS).map { c ->
                Json.obj("id" to c.id, "title" to c.title, "updatedAt" to c.updatedAt.toDouble(), "messages" to c.messages.map { m ->
                    val o = linkedMapOf<String, Any?>("role" to m.role, "text" to m.text)
                    m.mode?.let { o["mode"] = it }; m.note?.let { o["note"] = it }; if (m.error) o["error"] = true; m.retryText?.let { o["retryText"] = it }
                    o
                })
            })
            store.set(STORE_KEY, encoded)
            store.get(STORE_KEY) == encoded
        } catch (_: Exception) { false }
    }

    /** Check the stored result too: some key-value stores fail silently. */
    fun clearLocal(store: KeyValueStore): Boolean = try {
        store.set(STORE_KEY, "[]")
        store.get(STORE_KEY) == "[]"
    } catch (_: Exception) { false }

    fun persistReply(prev: List<SavedChat>, requestId: String, activeId: String, msgs: List<ChatMsg>, nowMs: Long): List<SavedChat>? =
        if (requestId == activeId) persist(prev, requestId, msgs, nowMs) else null

    /** persist(): title = first user message cut to 60, last 40 non-welcome messages, newest chat first, no-op when only the welcome exists. */
    fun persist(prev: List<SavedChat>, id: String, msgs: List<ChatMsg>, nowMs: Long): List<SavedChat> {
        val real = msgs.filter { !it.welcome }
        if (real.isEmpty()) return prev
        val title = (real.firstOrNull { it.role == "user" }?.text ?: "").take(60)
        return (listOf(SavedChat(id, title, nowMs, real.takeLast(40))) + prev.filter { it.id != id }).take(MAX_LOCAL_CHATS)
    }

    /** What ask() appends after a reply arrived (not after a thrown error). `local` is localSmartAnswer(question). */
    fun nextFromReply(base: List<ChatMsg>, r: AiReply, local: String): List<ChatMsg> = when {
        r.reason == "section_disabled" -> base + ChatMsg("assistant", ProductsSearchAssistantChrome.tr("المساعد غير متاح حاليًا."))
        !r.answer.isNullOrEmpty() -> base + ChatMsg("assistant", r.answer, mode = "ai")
        else -> {
            val why = when {
                r.reason == "daily_limit" -> ProductsSearchAssistantChrome.tr("وصلت للحد اليومي للأسئلة.")
                r.reason == "no_key" -> ProductsSearchAssistantChrome.tr("الرد الآلي مش مفعّل لسه.")
                !r.error.isNullOrEmpty() -> r.error
                else -> ProductsSearchAssistantChrome.tr("الرد الآلي مش متاح دلوقتي.")
            }
            base + ChatMsg("assistant", local, mode = "local", note = HomeProfileChrome.tr("{why} الإرشاد ده من دليل رفيق المحفوظ.", mapOf("why" to why)))
        }
    }

    /**
     * ask() threw: timeout (abort) or no network. The local guide answer was already computed
     * before the call, so a dead network answers from the saved directory with a plain note
     * instead of a bare error that throws that answer away. No local text = the old error row.
     */
    fun nextFromFailure(base: List<ChatMsg>, query: String, timedOut: Boolean, local: String = ""): List<ChatMsg> =
        if (local.isNotBlank()) base + ChatMsg("assistant", local, mode = "local",
            note = (if (timedOut) ProductsSearchAssistantChrome.tr("الرد الذكي اتأخر أكتر من اللازم.") else ProductsSearchAssistantChrome.tr("مقدرتش أوصل للسيرفر.")) + ProductsSearchAssistantChrome.tr(" الإرشاد ده من دليل رفيق المحفوظ."))
        else base + ChatMsg("assistant", if (timedOut) ProductsSearchAssistantChrome.tr("الرد اتأخر أكتر من اللازم.") else ProductsSearchAssistantChrome.tr("مقدرتش أوصل للسيرفر. اتأكد من النت."), error = true, retryText = query)

    fun remainingLine(remaining: Int, limit: Int) = ProductsSearchAssistantChrome.tr("فاضل {remaining} من {limit} سؤال النهارده", mapOf("remaining" to remaining, "limit" to limit))
    // A getter (main, 25 Dec): a stored val in an object is built once, so these four labels stayed in the
    // language the object was first touched in.
    val REPORT_REASONS: List<Pair<String, String>> get() = listOf("wrong" to ProductsSearchAssistantChrome.tr("غلط"), "harmful" to ProductsSearchAssistantChrome.tr("مؤذي"), "private" to ProductsSearchAssistantChrome.tr("بيانات خاصة"), "other" to ProductsSearchAssistantChrome.tr("غير ذلك"))
    val CHIPS = listOf("بطاقتي ضاعت أعمل إيه؟", "أقرب مترو لرمسيس", "أرقام الطوارئ")
}
