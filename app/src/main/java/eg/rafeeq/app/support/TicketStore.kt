package eg.rafeeq.app.support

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
    val localOnly: Boolean = true
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("kind", kind); put("name", name); put("email", email); put("text", text)
        put("status", status); put("lastBy", lastBy); put("lastReply", lastReply ?: JSONObject.NULL)
        put("unreadUser", unreadUser); put("tsMs", tsMs); put("updatedMs", updatedMs); put("localOnly", localOnly)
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
            localOnly = o.optBoolean("localOnly", true)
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
    suspend fun load(): TicketLoad
}

class LocalTicketSource(private val store: KeyValueStore) : TicketSource {
    override suspend fun load(): TicketLoad = TicketStore.read(store)
}

object TicketStore {
    const val KEY = "rafeeq_support_tickets"
    const val LOAD_ERROR = "سجل المحادثات ما اتحمّلش. جرّب تاني."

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
