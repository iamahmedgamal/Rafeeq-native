package eg.rafeeq.app.core

import org.json.JSONObject

/**
 * HTTP seam. The live implementation is [AndroidHttp] (HttpURLConnection against the deployment plus the
 * absolute third-party URLs the data sources use); tests and previews use [FakeHttp], and [OfflineHttp] is
 * the default so a build with no network wiring still runs.
 */
/** A response together with the status the server answered with, for endpoints where the code is the answer. */
data class HttpReply(val status: Int, val body: JSONObject?)

interface Http {
    suspend fun getJson(path: String, headers: Map<String, String> = emptyMap()): JSONObject?
    suspend fun postJson(path: String, body: JSONObject, headers: Map<String, String> = emptyMap()): JSONObject?

    /**
     * POST where the status code carries meaning: the promo endpoint answers 409 for "this token belongs to another
     * account" and 503 for "ask again", and a body-only seam cannot tell those apart. The default returns null, which
     * the caller reads as "this implementation cannot report a status" rather than as a refusal.
     */
    suspend fun postJsonForStatus(
        path: String, body: JSONObject, headers: Map<String, String> = emptyMap(),
    ): HttpReply? = null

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
