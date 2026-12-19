package eg.rafeeq.app.transit

import android.content.Context
import android.content.SharedPreferences
import eg.rafeeq.app.core.AndroidHttp
import eg.rafeeq.app.core.HttpUrl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.HttpURLConnection

/**
 * The one network call this source makes: bytes of a path on the deployment. A seam, so the rules above it can be
 * exercised without a deployment, and an implementation that cannot answer returns null rather than throwing.
 */
fun interface TransportPriceHttp {
    fun get(path: String): ByteArray?
}

/**
 * Where the refresh cadence is remembered. SharedPreferences in the app; a map in a test, so the rules above can
 * be exercised on the JVM without an Android runtime.
 */
interface TransportPriceStamp {
    fun last(): Long
    fun write(now: Long)
}

class PrefsTransportPriceStamp(private val prefs: SharedPreferences) : TransportPriceStamp {
    override fun last(): Long = prefs.getLong(KEY_LAST_REFRESH, 0L)
    override fun write(now: Long) {
        prefs.edit().putLong(KEY_LAST_REFRESH, now).apply()
    }

    private companion object {
        const val KEY_LAST_REFRESH = "last_refresh_ms"
    }
}

/**
 * The deployment's own copy of a published file, over the platform's connection (no OkHttp in this build).
 *
 * Bounded on purpose: eight seconds to connect, twenty to read, five megabytes at most. A captive portal, an HTML
 * error page, a slow tower or a wrong URL all end the same way — null, and the caller keeps what it already has.
 */
class UrlConnectionTransportPriceHttp(
    private val baseUrl: String = AndroidHttp.DEFAULT_BASE,
    private val connectTimeoutMs: Int = 8_000,
    private val readTimeoutMs: Int = 20_000,
) : TransportPriceHttp {

    override fun get(path: String): ByteArray? = runCatching {
        val conn = (HttpUrl.resolve(baseUrl, path).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            useCaches = false
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "Rafeeq/1.0 (+https://rafeeq-eg.pages.dev)")
            connectTimeout = connectTimeoutMs
            readTimeout = readTimeoutMs
        }
        try {
            if (conn.responseCode !in 200..299) return@runCatching null
            val out = ByteArrayOutputStream()
            conn.inputStream.use { input ->
                val buffer = ByteArray(16 * 1024)
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    out.write(buffer, 0, read)
                    if (out.size() > TransportPriceBatch.MAX_BYTES) return@runCatching null
                }
            }
            out.toByteArray()
        } finally {
            conn.disconnect()
        }
    }.getOrNull()
}

/**
 * Where the dated-price panel reads its snapshot from in production, in this order:
 *
 * 1. the snapshot this device installed from the network (disk, verified on every read),
 * 2. the site's published snapshot, fetched and verified, then installed atomically,
 * 3. the copy inside the APK — the offline floor, dated by its own set.
 *
 * The network is never reached from a screen: [refresh] runs from app start, at most once per
 * [REFRESH_INTERVAL_MS], and the panel only ever reads what is already on disk. A chunk that the installed
 * snapshot cannot serve (offline, or a file that fails its own checks) is never papered over with the bundled
 * chunk: rows from another travel day under this snapshot's date line is exactly the lie the panel is built to
 * avoid. Instead the snapshot is dropped, the last good one takes over, and the screen's own retry re-reads the
 * date line with the rows it can actually show.
 *
 * No row is ever invented here: every row comes from a published file whose name, count, digest (where the index
 * publishes one) and own dates agree with the index that named it.
 */
class TransportPriceStore private constructor(
    private val assets: TransportPriceSource,
    private val disk: TransportPriceDisk,
    private val http: TransportPriceHttp,
    private val stamp: TransportPriceStamp,
    private val clock: () -> Long,
) : TransportPriceSource {

    private class Resolved(val key: String?, val index: TransportPrices.Index)

    @Volatile
    private var resolved: Resolved? = null

    private val memory = object : LinkedHashMap<String, List<JMap>>(8, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, List<JMap>>): Boolean =
            size > MAX_CACHED_CHUNKS
    }

    override fun index(): TransportPrices.Index = resolve().index

    override fun rows(mode: String, file: String): List<JMap> {
        val snapshot = resolve()
        val key = snapshot.key ?: return assets.rows(mode, file)
        val target = TransportPriceBatch.originFor(snapshot.index, mode, file)
            ?: throw IllegalStateException("transportPrices: $mode/$file is not in the installed snapshot")
        val memoryKey = "$key/$mode/$file"
        synchronized(memory) { memory[memoryKey] }?.let { return it }

        val stored = disk.chunk(key, mode, file)
        if (stored != null) {
            val rows = parseRows(stored)
            if (TransportPriceBatch.shaOk(target.first, stored) &&
                TransportPriceBatch.chunkOk(target.second, target.first, rows)
            ) {
                return keep(memoryKey, rows ?: emptyList())
            }
            // Stored bytes that no longer verify are a bad batch, not a bad network: refuse it for good.
            fail(key, reject = true)
        }

        // The bus board's snapshot fallback is reached from a viewModelScope coroutine, which runs on Main, and the
        // panel's read runs on IO. A socket is never opened on the UI thread: a chunk that is not on disk yet is
        // reported as unavailable there, and the next read on an IO thread serves it.
        if (mainThread()) throw IllegalStateException("transportPrices: $mode/$file is not on disk yet")
        val fetched = http.get(TransportPriceBatch.chunkPath(mode, file))
            ?: fail(key, reject = false) // offline: the bundled copy answers on the next read, with its own dates
        val rows = parseRows(fetched)
        if (!TransportPriceBatch.shaOk(target.first, fetched) ||
            !TransportPriceBatch.chunkOk(target.second, target.first, rows)
        ) {
            fail(key, reject = true)
        }
        disk.putChunk(key, mode, file, fetched)
        return keep(memoryKey, rows ?: emptyList())
    }

    /**
     * Fetch the published index and install it when it passes [TransportPriceBatch]. Throttled, and stamped only
     * when the server actually answered with an index this device accepts, so a failed check retries on the next
     * launch instead of waiting out the interval.
     *
     * The new batch is proved before the pointer moves: one small chunk of it is fetched and checked against the
     * index that named it. An index whose own chunks disagree with it never becomes the live snapshot.
     */
    fun refresh(force: Boolean = false): Boolean {
        val now = clock()
        val last = stamp.last()
        if (!force && last > 0L && now - last < REFRESH_INTERVAL_MS) return false

        val text = http.get(TransportPriceBatch.INDEX_PATH)?.toString(Charsets.UTF_8) ?: return false
        val index = TransportPriceBatch.parseIndex(text)
        if (index == null || !TransportPriceBatch.dated(index)) return false
        val key = TransportPriceBatch.key(text)
        if (key == disk.currentKey() || disk.isRejected(key)) {
            stamp.write(now)
            return false
        }

        val probe = TransportPriceBatch.probeOrigin(index)
        val probeBytes: ByteArray? = if (probe == null) null else {
            val bytes = http.get(TransportPriceBatch.chunkPath(probe.mode, probe.origin.file)) ?: return false
            val rows = parseRows(bytes)
            if (!TransportPriceBatch.shaOk(probe.origin, bytes) ||
                !TransportPriceBatch.chunkOk(probe.dates, probe.origin, rows)
            ) {
                disk.reject(key)
                stamp.write(now)
                return false
            }
            bytes
        }

        val installed = disk.install(key, text)
        if (installed) {
            resolved = null
            synchronized(memory) { memory.clear() }
            if (probe != null && probeBytes != null) disk.putChunk(key, probe.mode, probe.origin.file, probeBytes)
        }
        stamp.write(now)
        return installed
    }

    private fun keep(memoryKey: String, rows: List<JMap>): List<JMap> {
        val display = latinDigitsRows(rows)
        synchronized(memory) { memory[memoryKey] = display }
        return display
    }

    /**
     * The snapshot a screen may read right now. An installed index that no longer reads — truncated, tampered
     * with, or never valid — is not a snapshot: the pointer goes back to the last good one, and when there is none
     * the bundled copy answers.
     */
    private fun resolve(depth: Int = 0): Resolved {
        val key = disk.currentKey()
        resolved?.let { if (it.key == key) return it }
        if (key == null) return Resolved(null, assets.index()).also { resolved = it }
        val text = disk.indexText(key)
        val index = text?.let { TransportPriceBatch.parseIndex(it) }
        if (index != null && TransportPriceBatch.dated(index)) {
            return Resolved(key, index).also { resolved = it }
        }
        disk.rollback(key, reject = true)
        resolved = null
        if (depth >= 2) return Resolved(null, assets.index()).also { resolved = it }
        return resolve(depth + 1)
    }

    private fun mainThread(): Boolean {
        // No main looper at all means this is not an Android main thread — a plain JVM unit test, where both
        // sides of the old == comparison were null and every read looked like a UI-thread read.
        val main = android.os.Looper.getMainLooper() ?: return false
        return android.os.Looper.myLooper() === main
    }

    private fun parseRows(bytes: ByteArray): List<JMap>? =
        (MiniJson.parse(String(bytes, Charsets.UTF_8)) as? List<*>)?.mapNotNull { it as? JMap }

    private fun fail(key: String, reject: Boolean): Nothing {
        disk.rollback(key, reject = reject)
        resolved = null
        synchronized(memory) { memory.clear() }
        throw IllegalStateException("transportPrices: snapshot $key cannot serve this chunk")
    }

    companion object {
        /** Six hours, the same floor the data packs use: a publish reaches a phone without a new APK, quietly. */
        const val REFRESH_INTERVAL_MS: Long = 6L * 60 * 60 * 1000
        private const val PREFS = "transportPrices"
        private const val MAX_CACHED_CHUNKS = 6

        @Volatile
        private var cached: TransportPriceStore? = null

        fun load(context: Context): TransportPriceStore = cached ?: synchronized(this) {
            val app = context.applicationContext
            cached ?: TransportPriceStore(
                assets = TransportPriceAssets.load(app),
                disk = TransportPriceDisk(File(app.filesDir, "transportPrices")),
                http = UrlConnectionTransportPriceHttp(),
                stamp = PrefsTransportPriceStamp(app.getSharedPreferences(PREFS, Context.MODE_PRIVATE)),
                clock = { System.currentTimeMillis() },
            ).also { cached = it }
        }

        /** Test seam: the same rules over parts a JVM test can supply, with no process-wide caching. */
        internal fun forTest(
            assets: TransportPriceSource,
            disk: TransportPriceDisk,
            http: TransportPriceHttp,
            stamp: TransportPriceStamp,
            clock: () -> Long = { 0L },
        ): TransportPriceStore = TransportPriceStore(assets, disk, http, stamp, clock)

        /** Fire-and-forget from MainActivity: off the main thread, throttled, never blocking launch. */
        fun refreshAsync(context: Context) {
            val app = context.applicationContext
            CoroutineScope(Dispatchers.IO).launch { runCatching { load(app).refresh() } }
        }
    }
}
