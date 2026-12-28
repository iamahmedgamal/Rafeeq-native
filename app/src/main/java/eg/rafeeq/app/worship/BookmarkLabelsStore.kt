package eg.rafeeq.app.worship

import eg.rafeeq.app.storage.KeyValueStore

/**
 * Local human-readable labels for Mushaf page bookmarks (e.g. page 42 -> "ورد الفجر").
 * Stored on this device separately from `rafeeq_mushaf_bookmarks` so synced bookmark pages
 * keep their exact schema.
 */
object BookmarkLabelsStore {
    const val KEY = "rfq_mushaf_bookmark_labels_v1"
    const val MAX_LABEL_LEN = 40

    fun parse(raw: String?): Map<Int, String> {
        if (raw.isNullOrBlank()) return emptyMap()
        val out = linkedMapOf<Int, String>()
        raw.lineSequence().forEach { line ->
            val tab = line.indexOf('\t')
            if (tab <= 0) return@forEach
            val page = line.substring(0, tab).trim().toIntOrNull()?.takeIf { it in 1..Khatma.TOTAL_PAGES } ?: return@forEach
            val label = clean(line.substring(tab + 1))
            if (label.isNotEmpty()) out[page] = label
        }
        return out
    }

    fun encode(labels: Map<Int, String>): String = labels.entries
        .filter { it.key in 1..Khatma.TOTAL_PAGES }
        .mapNotNull { (p, l) -> clean(l).takeIf { it.isNotEmpty() }?.let { "$p\t$it" } }
        .joinToString("\n")

    fun clean(raw: String): String = raw.replace('\t', ' ').replace('\n', ' ').trim().take(MAX_LABEL_LEN)

    fun read(store: KeyValueStore): Map<Int, String> = parse(store.get(KEY))

    fun setLabel(store: KeyValueStore, page: Int, rawLabel: String): Map<Int, String> {
        val next = read(store).toMutableMap()
        val cleaned = clean(rawLabel)
        if (cleaned.isEmpty()) next.remove(page) else if (page in 1..Khatma.TOTAL_PAGES) next[page] = cleaned
        store.set(KEY, encode(next))
        return next
    }
}
