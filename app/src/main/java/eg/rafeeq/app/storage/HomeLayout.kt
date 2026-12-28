package eg.rafeeq.app.storage

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject

/** The default is explicit so its restoration also syncs. */
data class HomeLayout(
    val hidden: Set<String> = emptySet(),
    val pinned: Set<String> = emptySet(),
    val wide: Set<String> = emptySet(),
) {
    fun visible(id: String) = id == "emergency" || id !in hidden

    fun toggleHidden(id: String): HomeLayout {
        if (id == "emergency") return this
        return if (id in hidden) copy(hidden = hidden - id)
        else copy(hidden = hidden + id, pinned = pinned - id)
    }

    fun togglePin(id: String) = if (id in pinned) copy(pinned = pinned - id)
        else copy(pinned = pinned + id, hidden = hidden - id)

    fun toggleWidth(id: String) = copy(wide = if (id in wide) wide - id else wide + id)

    fun <T> arrange(items: List<T>, id: (T) -> String): List<T> =
        items.filter { visible(id(it)) }.sortedBy { id(it) !in pinned }

    /** Wide tiles occupy a full row. The same packing is used during dragging. */
    fun <T> rows(items: List<T>, columns: Int, id: (T) -> String): List<List<T>> {
        val out = mutableListOf<List<T>>()
        var row = mutableListOf<T>()
        fun finish() {
            if (row.isNotEmpty()) out.add(row)
            row = mutableListOf()
        }
        for (item in items) {
            val full = id(item) in wide
            if (full) finish()
            row.add(item)
            if (full || row.size >= columns.coerceAtLeast(1)) finish()
        }
        finish()
        return out
    }
}

object HomeLayoutStore {
    const val KEY = "rfq_home_layout_v1"
    private val updates = MutableStateFlow(0L)
    val revision: StateFlow<Long> = updates
    @Synchronized fun changed() { updates.value += 1L }
    private val valid = Regex("[a-z][a-z0-9_-]{0,39}")

    fun decode(raw: String?): HomeLayout? {
        if (raw == null) return HomeLayout()
        if (raw.length > 12_000) return null
        return runCatching {
            val obj = JSONObject(raw)
            require(obj.optInt("v") == 1)
            fun ids(key: String): Set<String> {
                val list = obj.getJSONArray(key)
                require(list.length() <= 80)
                return (0 until list.length()).map {
                    val id = list.get(it) as String
                    require(valid.matches(id))
                    id
                }.toSet()
            }
            val hidden = ids("hide") - "emergency"
            HomeLayout(hidden, ids("pin") - hidden, ids("wide"))
        }.getOrNull()
    }

    fun read(store: KeyValueStore): HomeLayout? = decode(store.get(KEY))

    fun save(store: KeyValueStore, layout: HomeLayout) {
        val json = JSONObject().put("v", 1)
            .put("hide", JSONArray(layout.hidden.sorted()))
            .put("pin", JSONArray(layout.pinned.sorted()))
            .put("wide", JSONArray(layout.wide.sorted())).toString()
        if (json != store.get(KEY)) {
            store.set(KEY, json)
            changed()
        }
    }
}
