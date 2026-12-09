package eg.rafeeq.app.transit

import android.content.Context

/**
 * Where the dated-price panel reads its snapshot from. Production reads the bundled assets; the shot test reads the
 * same files from the project tree, so a render shows the shipped numbers rather than invented rows.
 */
interface TransportPriceSource {
    /** The snapshot index. Throws when the asset is missing or not the shape this panel reads. */
    fun index(): TransportPrices.Index

    /** One origin's rows. Throws when that chunk is missing. */
    fun rows(mode: String, file: String): List<JMap>
}

/**
 * The bundled snapshot: the index and one chunk per origin, stored as plain JSON under assets (binaries cannot go
 * through the snapshot-push route, so the snapshot ships uncompressed; the stale .gz files still sit in the repo
 * as dead files until a real git checkout removes them — this reader never opens them).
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

    override fun index(): TransportPrices.Index {
        val root = MiniJson.parse(text(TransportPrices.INDEX_ASSET))
        return TransportPrices.index(root)
            ?: throw IllegalStateException("transportPrices index is not the snapshot shape")
    }

    override fun rows(mode: String, file: String): List<JMap> {
        val key = "$mode/$file"
        synchronized(memory) { memory[key] }?.let { return it }
        val raw = MiniJson.parse(text(TransportPrices.chunkAsset(mode, file)))
        val parsed = (raw as? List<*>)?.mapNotNull { it as? JMap } ?: emptyList()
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
