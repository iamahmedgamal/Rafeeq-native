package eg.rafeeq.app.core

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * The live [Http]: the same Pages deployment the web app talks to, over the platform's own connection.
 *
 * There is no OkHttp in this build's dependency set, and none can be added without a network fetch, so this is
 * `HttpURLConnection` doing the one thing the seam needs - a body in, a body out. A network failure throws
 * (the caller shows its connection message); a response that is not JSON returns null, which is how the seam says
 * "the server answered with something that is not an answer".
 */
class AndroidHttp(private val baseUrl: String = DEFAULT_BASE) : Http {
    companion object {
        const val DEFAULT_BASE = "https://rafeeq-eg.pages.dev"
        const val CONNECT_TIMEOUT_MS = 10_000
        const val READ_TIMEOUT_MS = 25_000
        const val MAX_JSON_BYTES = 2 * 1024 * 1024
        const val MAX_BIN_BYTES = 16 * 1024 * 1024
    }

    private fun readBounded(stream: java.io.InputStream, maxBytes: Int): ByteArray? {
        val out = java.io.ByteArrayOutputStream()
        val buf = ByteArray(8192)
        var total = 0
        while (true) {
            val n = stream.read(buf)
            if (n <= 0) break
            total += n
            if (total > maxBytes) return null
            out.write(buf, 0, n)
        }
        return out.toByteArray()
    }

    override suspend fun getJson(path: String, headers: Map<String, String>): JSONObject? =
        call("GET", path, null, headers)

    override suspend fun postJson(path: String, body: JSONObject, headers: Map<String, String>): JSONObject? =
        call("POST", path, body, headers)

    /** Raw bytes from wherever they live: the page rasters are on the Quran CDN, not on the deployment. */
    override suspend fun getBytes(url: String): ByteArray? =
        withContext(Dispatchers.IO) {
            val conn = open("GET", url, emptyMap())
            try {
                if (conn.responseCode !in 200..299) null else conn.inputStream.use { readBounded(it, MAX_BIN_BYTES) }
            } catch (e: IOException) {
                throw e
            } finally {
                conn.disconnect()
            }
        }

    private fun open(method: String, path: String, headers: Map<String, String>): HttpURLConnection {
        val url = try { HttpUrl.resolve(baseUrl, path) } catch (e: Exception) { throw IOException("bad url $path") }
        return (url.openConnection() as HttpURLConnection).apply {
            requestMethod = method
            connectTimeout = CONNECT_TIMEOUT_MS
            readTimeout = READ_TIMEOUT_MS
            headers.forEach { (k, v) -> setRequestProperty(k, v) }
        }
    }

    private suspend fun call(method: String, path: String, body: JSONObject?, headers: Map<String, String>): JSONObject? =
        withContext(Dispatchers.IO) {
            val conn = open(method, path, headers).apply {
                if (body != null) {
                    doOutput = true
                    setRequestProperty("Content-Type", "application/json")
                }
            }
            try {
                if (body != null) conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
                val code = conn.responseCode
                val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                val bytes = stream?.use { readBounded(it, MAX_JSON_BYTES) } ?: return@withContext null
                val text = String(bytes, Charsets.UTF_8)
                // The endpoints answer JSON on success and on a refusal alike; anything else is not an answer.
                try { JSONObject(text) } catch (e: Exception) { null }
            } catch (e: IOException) {
                throw e
            } finally {
                conn.disconnect()
            }
        }
}
