package eg.rafeeq.app.transit

import android.content.Context
import java.util.zip.GZIPInputStream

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
 * The bundled snapshot: the index (~4 kB gzipped) and one chunk per origin, stored gzipped under assets. The JSON is
 * 16.8 MB uncompressed and 0.62 MB gzipped, which is why it ships compressed rather than as raw assets.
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

    private fun text(asset: String): String = ctx.assets.open(asset).use { raw ->
        GZIPInputStream(raw).bufferedReader(Charsets.UTF_8).use { it.readText() }
    }

    companion object {
        /** Legacy kept its own unbounded Map plus four localStorage entries; six is enough for a session's lookups. */
        private const val MAX_CACHED_CHUNKS = 6

        @Volatile private var cached: TransportPriceAssets? = null

        fun load(ctx: Context): TransportPriceAssets = cached ?: synchronized(this) {
            cached ?: TransportPriceAssets(ctx.applicationContext).also { cached = it }
        }
    }
}
