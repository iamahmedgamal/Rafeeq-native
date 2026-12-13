package eg.rafeeq.app.mushaf

import java.io.File
import java.io.InputStream

/**
 * Seams (dependency-inversion boundaries) for the Mushaf module, following
 * the native repo's established convention: small interfaces with a plain
 * production implementation, so the logic stays unit-testable on the JVM
 * without Android (same shape as e.g. ExpensesKeyValue in the expenses
 * parity harness — get/set/remove over a String store).
 *
 * No new dependencies: HTTP is java.net.HttpURLConnection, files are
 * java.io.File, preferences are a String key/value store the app wires to
 * SharedPreferences / DataStore. Nothing here needs OkHttp, Coil, Room,
 * ExoPlayer or any paid SDK.
 */

/** Minimal HTTP surface the Mushaf needs. Implemented by [MushafHttpClient]. */
interface MushafHttp {
    /**
     * HEAD request. Returns the status code, or -1 on transport failure.
     * Response headers are exposed so callers can check content-type/length.
     */
    fun head(url: String, timeoutMs: Int = 10_000): HttpHeadResult

    /**
     * GET request. When [rangeStart]/[rangeEnd] are given, sends
     * `Range: bytes=start-end` and expects 206 (a server may still answer
     * 200 with the full body; callers must not assume a partial body).
     * The caller owns closing the returned stream. Throws [java.io.IOException]
     * on transport failure; non-2xx is reported via [HttpGetResult.status]
     * with a null stream.
     */
    fun get(url: String, rangeStart: Long? = null, rangeEnd: Long? = null, timeoutMs: Int = 30_000): HttpGetResult
}

data class HttpHeadResult(val status: Int, val contentType: String?, val contentLength: Long?)

data class HttpGetResult(val status: Int, val contentType: String?, val stream: InputStream?)

/** String key/value store (SharedPreferences / DataStore on device, a Map in tests). */
interface MushafKeyValue {
    fun get(key: String): String?
    fun set(key: String, value: String)
    fun remove(key: String)
}

/** Disk layout for cached Mushaf files. Implemented by [MushafDiskStore]. */
interface MushafFileStore {
    /** File that holds page [page] in [format], creating parent dirs on demand. */
    fun pageFile(page: Int, format: MushafPageFormat): File

    /** File that holds the ayahinfo DB for [width], if downloaded. */
    fun ayahinfoFile(width: Int): File

    /** All stored page files, for counting / repair sweeps. */
    fun listPageFiles(): List<File>

    /** Deletes every cached Mushaf file. Returns true if the store is empty after. */
    fun clearAll(): Boolean
}

enum class MushafPageFormat(val extension: String) {
    /** Rendered Madani page image (PNG). Only stored after a verified probe. */
    PNG("png"),

    /** Ligature-based SVG page (the verified live source). */
    SVG("svg")
}

/** Clock seam, so resume timestamps are testable. */
interface MushafClock {
    fun nowMillis(): Long
}

class SystemMushafClock : MushafClock {
    override fun nowMillis(): Long = System.currentTimeMillis()
}
