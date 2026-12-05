package eg.rafeeq.app.storage

import org.json.JSONArray

/** Stand-in for the legacy localStorage: same keys, string values. LegacyImport fills it from the old WebView dump. */
interface KeyValueStore { fun get(key: String): String?; fun set(key: String, value: String); fun remove(key: String) }

class MemoryStore(init: Map<String, String> = emptyMap()) : KeyValueStore {
    val map = init.toMutableMap()
    override fun get(key: String) = map[key]
    override fun set(key: String, value: String) { map[key] = value }
    override fun remove(key: String) { map.remove(key) }
}

/** HomeHub.jsx:79-81 rfq_home_order. */
object HomeOrderStore {
    const val KEY = "rfq_home_order"
    fun load(s: KeyValueStore): List<String>? = try {
        val a = JSONArray(s.get(KEY) ?: "null")
        (0 until a.length()).mapNotNull { a.opt(it) as? String }
    } catch (e: Exception) { null }
    fun save(s: KeyValueStore, next: List<String>?) { if (next != null) s.set(KEY, JSONArray(next).toString()) else s.remove(KEY) }
}
