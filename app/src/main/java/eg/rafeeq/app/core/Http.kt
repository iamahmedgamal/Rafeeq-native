package eg.rafeeq.app.core

import org.json.JSONObject

/**
 * HTTP seam. The live implementation is [AndroidHttp] (HttpURLConnection against the deployment plus the
 * absolute third-party URLs the data sources use); tests and previews use [FakeHttp], and [OfflineHttp] is
 * the default so a build with no network wiring still runs.
 */
interface Http {
    suspend fun getJson(path: String, headers: Map<String, String> = emptyMap()): JSONObject?
    suspend fun postJson(path: String, body: JSONObject, headers: Map<String, String> = emptyMap()): JSONObject?

    /**
     * Raw bytes of a public resource: the mushaf page rasters are PNG, not JSON. An implementation that
     * only speaks JSON returns null, which the caller reads as "not fetched", never as an empty file.
     */
    suspend fun getBytes(url: String): ByteArray? = null
}

class FakeHttp(private val routes: Map<String, JSONObject?> = emptyMap()) : Http {
    val calls = mutableListOf<String>()
    override suspend fun getJson(path: String, headers: Map<String, String>): JSONObject? { calls += "GET $path"; return routes[path] }
    override suspend fun postJson(path: String, body: JSONObject, headers: Map<String, String>): JSONObject? { calls += "POST $path"; return routes[path] }
}

/** No network at all: every call returns null (the screens show their offline/empty state). Default until live wiring exists. */
object OfflineHttp : Http {
    override suspend fun getJson(path: String, headers: Map<String, String>): JSONObject? = null
    override suspend fun postJson(path: String, body: JSONObject, headers: Map<String, String>): JSONObject? = null
}
