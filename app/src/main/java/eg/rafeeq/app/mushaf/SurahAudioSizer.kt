package eg.rafeeq.app.mushaf

import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * How big is a surah's recitation file, before anybody downloads it?
 *
 * The API cannot say: `files.original.bytes` is null for every recitation
 * checked on 2026-12-21 (husary/r1 and alafasy/r1, and still null with
 * `?all=true`), and the documented lighter tiers (`mp3_64`, `opus_48`) are not
 * in the live payload either — `files` carries `original` only. So the size
 * has to be asked of the CDN itself.
 *
 * The CDN answers a one-byte range request with `206` and
 * `Content-Range: bytes 0-0/<total>` (checked live), which is the whole trick:
 * one byte of traffic for the exact size. `HttpURLConnection` follows the
 * server's redirect to the real file, so the probe lands on the final host.
 *
 * The probe is a seam ([SizeProbe]) so the screen's logic is testable without
 * a network, and [ContentRange.parseTotal] is a pure function with its own
 * tests.
 */
interface SizeProbe {
    /** Total bytes of [url], or null when the server would not say. */
    fun sizeBytes(url: String, timeoutMs: Int = 15_000): Long?
}

object ContentRange {

    /**
     * `bytes 0-0/191343486` -> `191343486`; `bytes 0-0/*` -> null.
     * Also accepts a bare `*/1234` form.
     */
    fun parseTotal(header: String?): Long? {
        val text = header?.trim().orEmpty()
        if (text.isEmpty()) return null
        val slash = text.lastIndexOf('/')
        if (slash < 0 || slash == text.length - 1) return null
        val total = text.substring(slash + 1).trim()
        if (total == "*") return null
        return total.toLongOrNull()?.takeIf { it > 0 }
    }
}

class HttpRangeSizeProbe(
    private val userAgent: String = "Rafeeq-Mushaf/1.0 (Android)"
) : SizeProbe {

    override fun sizeBytes(url: String, timeoutMs: Int): Long? {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(url).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = timeoutMs
                readTimeout = timeoutMs
                instanceFollowRedirects = true
                setRequestProperty("User-Agent", userAgent)
                setRequestProperty("Range", "bytes=0-0")
            }
            val status = conn.responseCode
            // Drain the single byte so the connection is reusable.
            try {
                conn.inputStream?.use { it.read() }
            } catch (_: IOException) {
            }
            when (status) {
                206 -> ContentRange.parseTotal(conn.getHeaderField("Content-Range"))
                // A server that ignores Range answers 200 with the whole length.
                200 -> conn.contentLengthLong.takeIf { it > 0 }
                else -> null
            }
        } catch (_: IOException) {
            null
        } catch (_: RuntimeException) {
            null
        } finally {
            conn?.disconnect()
        }
    }
}
