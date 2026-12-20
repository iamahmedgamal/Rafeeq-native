package eg.rafeeq.app.transit.bus

import android.content.Context
import eg.rafeeq.app.transit.MiniJson

/**
 * The published bus class names: a class whose operator publishes an Arabic name is shown in Arabic, and a class
 * with no published Arabic is shown in the Latin the source itself uses (main, 20 Dec). Nothing is translated:
 * these are brand names, and a made-up Arabic name for «Royal» or «Five stars» would be our words, not theirs.
 *
 * The table lives in the app's assets (`data/bus-class-names.json`, copied from the web's
 * `docs/data/bus-class-names-2026-12-20.json`) so the screen and the site read one list.
 */
object BusClassNames {

    const val ASSET = "data/bus-class-names.json"

    @Volatile
    private var table: Map<String, String> = emptyMap()

    @Volatile
    private var loaded = false

    /** Loads once per process; a missing or broken asset leaves the table empty and the source text is shown. */
    fun load(context: Context) {
        if (loaded) return
        synchronized(this) {
            if (loaded) return
            table = runCatching {
                val text = context.applicationContext.assets.open(ASSET).bufferedReader(Charsets.UTF_8).use { it.readText() }
                val root = MiniJson.parse(text) as? Map<*, *> ?: return@runCatching emptyMap<String, String>()
                val rows = root["classes"] as? List<*> ?: return@runCatching emptyMap<String, String>()
                buildMap {
                    rows.forEach { raw ->
                        val m = raw as? Map<*, *> ?: return@forEach
                        val operator = (m["operator"] as? String).orEmpty().trim()
                        val name = (m["raw"] as? String).orEmpty().trim()
                        val arabic = (m["arabic"] as? String).orEmpty().trim()
                        val status = (m["status"] as? String).orEmpty().trim()
                        if (operator.isEmpty() || name.isEmpty()) return@forEach
                        // Only a published name is used. A row that exists but has no published Arabic is
                        // deliberately absent from the map, so the source's own Latin is what shows.
                        if (status == "published" && arabic.isNotEmpty()) put(key(operator, name), arabic)
                    }
                }
            }.getOrDefault(emptyMap())
            loaded = true
        }
    }

    /** What the screen shows for one class: the published Arabic when there is one, otherwise the source's own text. */
    fun display(operator: String?, className: String?): String? {
        val name = className?.trim().orEmpty()
        if (name.isEmpty()) return null
        val published = table[key(operator.orEmpty().trim(), name)]
        return published ?: name
    }

    /** The map is keyed by operator and the source's own spelling, case-insensitively: the same class is spelled
     *  «VIP», «vip» and «V.I.P» across operators, and one operator's «Royal» is not another's. */
    private fun key(operator: String, name: String): String = operator.lowercase() + "|" + name.lowercase()
}
