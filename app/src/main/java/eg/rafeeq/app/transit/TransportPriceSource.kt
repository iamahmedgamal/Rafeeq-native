package eg.rafeeq.app.transit

import android.content.Context
import eg.rafeeq.app.core.ArabicDigits.latinDigits

/**
 * Where the dated-price panel reads its snapshot from. Production reads [TransportPriceStore]: the snapshot the site
 * publishes, cached on disk and verified, with the bundled assets as its offline floor. The shot test reads those
 * same bundled files from the project tree, so a render shows the shipped numbers rather than invented rows.
 */
interface TransportPriceSource {
    /** The snapshot index. Throws when the asset is missing or not the shape this panel reads. */
    fun index(): TransportPrices.Index

    /** One origin's rows. Throws when that chunk is missing. */
    fun rows(mode: String, file: String): List<JMap>
}

/**
 * The bundled snapshot: the index and one chunk per origin, stored as plain JSON under assets (binaries cannot go
 * through the snapshot-push route, so the snapshot ships uncompressed; the stale .gz twins were
 * deleted 2026-12-17 and this reader never opened them).
 * Sizes from the React release-candidate snapshot (2026-12-09): index 52,281 B; bus 2,506,841 B in 305 files;
 * train 17,375,706 B in 39 files; 19,934,828 B in total. Chunk file names are unique across the four bus date sets,
 * so the "$mode/$file" memory key below cannot serve one set's rows under another set's date line.
 *
 * Chunks are parsed once and kept in memory. Legacy also persisted the last four chunks to localStorage so a repeat
 * lookup worked offline; a bundled asset is already offline and instant, so the port keeps only the memory cache and
 * adds no new storage key.
 */
class TransportPriceAssets private constructor(private val ctx: Context) : TransportPriceSource {

    private val memory = object : LinkedHashMap<String, List<JMap>>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<JMap>>): Boolean = size > MAX_CACHED_CHUNKS
    }

    @Volatile private var cachedIndex: TransportPrices.Index? = null

    override fun index(): TransportPrices.Index {
        cachedIndex?.let { return it }
        val root = MiniJson.parse(text(TransportPrices.INDEX_ASSET))
        val parsed = TransportPrices.index(root)
            ?: throw IllegalStateException("transportPrices index is not the snapshot shape")
        cachedIndex = parsed
        return parsed
    }

    override fun rows(mode: String, file: String): List<JMap> {
        val key = "$mode/$file"
        synchronized(memory) { memory[key] }?.let { return it }
        val raw = MiniJson.parse(text(TransportPrices.chunkAsset(mode, file)))
        val parsed = latinDigitsRows((raw as? List<*>)?.mapNotNull { it as? JMap } ?: emptyList())
        synchronized(memory) { memory[key] = parsed }
        return parsed
    }

    private fun text(asset: String): String =
        ctx.assets.open(asset).bufferedReader(Charsets.UTF_8).use { it.readText() }

    companion object {
        /** Legacy kept its own unbounded Map plus four localStorage entries; six is enough for a session's lookups. */
        private const val MAX_CACHED_CHUNKS = 6

        @Volatile private var cached: TransportPriceAssets? = null

        fun load(ctx: Context): TransportPriceAssets = cached ?: synchronized(this) {
            cached ?: TransportPriceAssets(ctx.applicationContext).also { cached = it }
        }
    }
}

// Display conversion only: a chunk keeps its source digits, whether it was read from the APK or downloaded.
// Identity/link values are never rewritten. One implementation, because a downloaded row and a bundled row are
// printed by the same row renderer and must read the same.
internal val NON_DISPLAY_KEYS = setOf("id", "url", "link", "href", "file", "gtin")

internal fun latinDigitsRows(rows: List<JMap>): List<JMap> =
    rows.map { row -> row.mapValues { (k, v) -> latinDigitsDeep(v, k) } }

internal fun latinDigitsDeep(value: Any?, key: String): Any? = when (value) {
    is String ->
        if (key in NON_DISPLAY_KEYS || value.startsWith("http")) value else latinDigits(value)
    is List<*> -> value.map { latinDigitsDeep(it, key) }
    is Map<*, *> -> value.entries.associate { (k, v) ->
        k to latinDigitsDeep(v, k as? String ?: "")
    }
    else -> value
}
