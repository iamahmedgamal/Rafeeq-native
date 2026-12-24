package eg.rafeeq.app.support

import eg.rafeeq.app.i18n.HomeProfileChrome
import eg.rafeeq.app.storage.KeyValueStore
import org.json.JSONArray
import org.json.JSONObject

/**
 * Tickets kept on the device.
 *
 * The portal's real store is a server (legacy reads a Firestore collection), and that is not wired. Until it is,
 * a ticket written here has been saved and has not been sent, and `localOnly` says so: the list shows it with its
 * own badge rather than "قيد المراجعة", which would claim the team has seen it.
 */
/** One message in a ticket. A message written here has not been sent, and `localOnly` carries that. */
data class ThreadMessage(val by: String, val text: String, val tsMs: Long, val localOnly: Boolean = true) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("by", by); put("text", text); put("tsMs", tsMs); put("localOnly", localOnly)
    }
    companion object {
        fun fromJson(o: JSONObject) = ThreadMessage(
            by = o.optString("by").ifBlank { "user" },
            text = o.optString("text"),
            tsMs = o.optLong("tsMs"),
            localOnly = o.optBoolean("localOnly", true)
        )
    }
}

data class LocalTicket(
    val id: String,
    val kind: String,
    val name: String,
    val email: String,
    val text: String,
    val status: String = "open",
    val lastBy: String = "user",
    val lastReply: String? = null,
    val unreadUser: Boolean = false,
    val tsMs: Long = 0L,
    val updatedMs: Long = 0L,
    val localOnly: Boolean = true,
    val thread: List<ThreadMessage> = emptyList(),
    /** The device fields the ticket carries (App.jsx:850). Empty on a ticket saved before this existed. */
    val metaJson: String = "",
    /**
     * The payment block when this ticket is a Pro request: which plan, how much, the transfer date, the screenshot and
     * the account it belongs to, as one JSON object. Empty on every other ticket.
     */
    val paymentJson: String = ""
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("kind", kind); put("name", name); put("email", email); put("text", text)
        put("status", status); put("lastBy", lastBy); put("lastReply", lastReply ?: JSONObject.NULL)
        put("unreadUser", unreadUser); put("tsMs", tsMs); put("updatedMs", updatedMs); put("localOnly", localOnly)
        val a = JSONArray(); thread.forEach { a.put(it.toJson()) }; put("thread", a)
        put("metaJson", metaJson)
        put("paymentJson", paymentJson)
    }

    companion object {
        fun fromJson(o: JSONObject) = LocalTicket(
            id = o.optString("id"),
            kind = o.optString("kind"),
            name = o.optString("name"),
            email = o.optString("email"),
            text = o.optString("text"),
            status = o.optString("status").ifBlank { "open" },
            lastBy = o.optString("lastBy").ifBlank { "user" },
            lastReply = if (o.isNull("lastReply")) null else o.optString("lastReply").ifBlank { null },
            unreadUser = o.optBoolean("unreadUser"),
            tsMs = o.optLong("tsMs"),
            updatedMs = o.optLong("updatedMs"),
            localOnly = o.optBoolean("localOnly", true),
            thread = try {
                val a = o.optJSONArray("thread") ?: JSONArray()
                (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { ThreadMessage.fromJson(it) }
            } catch (e: Exception) { emptyList() },
            metaJson = o.optString("metaJson"),
            paymentJson = o.optString("paymentJson")
        )
    }
}

/** What a load produced. There is no server yet, so the only failure is unreadable local data - which is real. */
sealed interface TicketLoad {
    data class Loaded(val items: List<LocalTicket>) : TicketLoad
    data class Failed(val message: String) : TicketLoad
}

/**
 * Where the list comes from. Today the only implementation is the device; the day a server exists it becomes
 * another implementation and the screen keeps its loading, empty, error and retry states as they are drawn now.
 */
interface TicketSource {
    /** Whether this source actually sends. The screen's confirmation line and badge depend on it. */
    val sends: Boolean
    suspend fun load(): TicketLoad
    /** Writes a new ticket and returns the reloaded list. */
    suspend fun create(ticket: LocalTicket, uid: String?, meta: DeviceMeta?): TicketLoad
    /** Appends a reply and returns the reloaded list. */
    suspend fun reply(ticketId: String, text: String, nowMs: Long): TicketLoad
}

class LocalTicketSource(private val store: KeyValueStore) : TicketSource {
    override val sends: Boolean = false
    override suspend fun load(): TicketLoad = TicketStore.read(store)

    /** Nothing to send and nobody to send it to, so the owner's id is not needed here. */
    override suspend fun create(ticket: LocalTicket, uid: String?, meta: DeviceMeta?): TicketLoad =
        TicketLoad.Loaded(TicketStore.add(store, ticket))

    override suspend fun reply(ticketId: String, text: String, nowMs: Long): TicketLoad {
        val current = TicketStore.read(store)
        val items = (current as? TicketLoad.Loaded)?.items ?: return current
        val t = items.firstOrNull { it.id == ticketId } ?: return TicketLoad.Failed(TicketStore.LOAD_ERROR)
        if (!TicketRules.canReply(t.status)) return TicketLoad.Failed(TicketRules.CLOSED_NOTE)
        if (text.isBlank()) return current
        val updated = t.copy(
            thread = t.thread + ThreadMessage("user", text.trim(), nowMs),
            status = "open", lastBy = "user", updatedMs = nowMs, localOnly = true
        )
        return TicketLoad.Loaded(TicketStore.add(store, updated))
    }
}

object TicketStore {
    const val KEY = "rafeeq_support_tickets"
    // A getter, not a stored val (main, 24 Dec): a val is evaluated when the object is first touched, which can
    // be before the person's language is known - the sentence then stays in that language for the whole process.
    val LOAD_ERROR: String get() = HomeProfileChrome.tr("سجل المحادثات ما اتحمّلش. جرّب تاني.")

    /** The seam's read: a stored list that will not parse is a failure to show, not an empty list to hide. */
    fun read(s: KeyValueStore): TicketLoad = try {
        val raw = s.get(KEY)
        if (raw.isNullOrBlank()) TicketLoad.Loaded(emptyList())
        else {
            val a = JSONArray(raw)
            TicketLoad.Loaded(
                (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { LocalTicket.fromJson(it) }
                    .sortedByDescending { maxOf(it.updatedMs, it.tsMs) }
            )
        }
    } catch (e: Exception) { TicketLoad.Failed(LOAD_ERROR) }

    /** Newest activity first, as legacy sorts on `updatedAt || ts`. A row that will not parse is dropped, not fatal. */
    fun load(s: KeyValueStore): List<LocalTicket> = try {
        val a = JSONArray(s.get(KEY) ?: "[]")
        (0 until a.length()).mapNotNull { a.optJSONObject(it) }.map { LocalTicket.fromJson(it) }
            .sortedByDescending { maxOf(it.updatedMs, it.tsMs) }
    } catch (e: Exception) { emptyList() }

    fun save(s: KeyValueStore, list: List<LocalTicket>) {
        val a = JSONArray()
        list.forEach { a.put(it.toJson()) }
        s.set(KEY, a.toString())
    }

    fun add(s: KeyValueStore, t: LocalTicket): List<LocalTicket> =
        (listOf(t) + load(s).filterNot { it.id == t.id }).sortedByDescending { maxOf(it.updatedMs, it.tsMs) }
            .also { save(s, it) }

    fun unreadCount(s: KeyValueStore): Int = load(s).count { it.unreadUser }
}
