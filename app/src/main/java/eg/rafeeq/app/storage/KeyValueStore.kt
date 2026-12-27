package eg.rafeeq.app.storage

import org.json.JSONArray

/** Stand-in for the legacy localStorage: same keys, string values. LegacyImport fills it from the old WebView dump. */
interface KeyValueStore {
    fun get(key: String): String?
    fun set(key: String, value: String)
    fun remove(key: String)

    /** One durable batch for crash-sensitive vault metadata. Unsupported stores fail closed. */
    fun writeDurably(changes: Map<String, String?>): Boolean = false

    /**
     * Every key this store holds. The default is none, so a store that cannot enumerate stays compilable; the two real
     * stores and the lane wrappers override it. A wipe reads this, so a store that cannot list itself cannot be
     * silently reported as cleared.
     */
    fun keys(): Set<String> = emptySet()
}

class MemoryStore(init: Map<String, String> = emptyMap()) : KeyValueStore {
    val map = init.toMutableMap()
    override fun get(key: String) = map[key]
    override fun set(key: String, value: String) { map[key] = value }
    override fun remove(key: String) { map.remove(key) }
    override fun keys(): Set<String> = map.keys.toSet()
    override fun writeDurably(changes: Map<String, String?>): Boolean {
        for ((key, value) in changes) if (value == null) remove(key) else set(key, value)
        return true
    }
}

/** Whether the home already taught the long-press-to-arrange gesture. One line in the same store
 *  the order itself uses, so the hint survives a cold start instead of returning on every launch. */
object HomeHintStore {
    const val KEY = "rfq_home_order_hint_seen"
    fun seen(s: KeyValueStore): Boolean = s.get(KEY) == "1"
    fun mark(s: KeyValueStore) { s.set(KEY, "1") }
}

/** HomeHub.jsx:79-81 rfq_home_order. */
object HomeOrderStore {
    // Signal local edits and remote applies without keeping any account data in memory.
    private val changes = kotlinx.coroutines.flow.MutableStateFlow(0L)
    val revision: kotlinx.coroutines.flow.StateFlow<Long> = changes
    fun visible(s: KeyValueStore) = load(s)?.takeIf { it.isNotEmpty() }

    // [] is the explicit default synced to other devices. Absence means a fresh install.
    fun choose(s: KeyValueStore, order: List<String>?) = save(s, order.orEmpty())

    const val KEY = "rfq_home_order"
    fun load(s: KeyValueStore): List<String>? = try {
        val a = JSONArray(s.get(KEY) ?: "null")
        (0 until a.length()).mapNotNull { a.opt(it) as? String }
    } catch (e: Exception) { null }
    fun save(s: KeyValueStore, next: List<String>?) {
        if (next != null) s.set(KEY, JSONArray(next).toString()) else s.remove(KEY)
        synchronized(changes) { changes.value += 1L }
    }
}
