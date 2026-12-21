package eg.rafeeq.app.mushaf

import java.io.ByteArrayInputStream
import java.io.InputStream

/**
 * Shared helpers for the mp3quran v4 tests: the real API responses captured
 * on 2026-12-21 live in `app/src/test/resources/mp3quran/`, and this fake
 * serves them (or any bytes) through the module's [MushafHttp] seam.
 */
object Mp3QuranTestSupport {

    fun fixture(name: String): String {
        val stream = Mp3QuranTestSupport::class.java.classLoader
            ?.getResourceAsStream("mp3quran/$name")
            ?: error("fixture mp3quran/$name not found")
        return stream.use { it.readBytes().toString(Charsets.UTF_8) }
    }

    class FakeHttp(
        private val body: ByteArray = ByteArray(0),
        private val status: Int = 200,
        private val contentType: String? = "application/json"
    ) : MushafHttp {
        val requested = mutableListOf<String>()

        override fun head(url: String, timeoutMs: Int): HttpHeadResult =
            HttpHeadResult(status, contentType, body.size.toLong())

        override fun get(url: String, rangeStart: Long?, rangeEnd: Long?, timeoutMs: Int): HttpGetResult {
            requested += url
            val stream: InputStream? = if (status in 200..299) ByteArrayInputStream(body) else null
            return HttpGetResult(status, contentType, stream)
        }
    }

    fun jsonHttp(json: String) = FakeHttp(json.toByteArray(Charsets.UTF_8))

    /** Serves a different body per URL, for the two-page catalogue tests. */
    class RoutingHttp(private val routes: Map<String, String>) : MushafHttp {
        val requested = mutableListOf<String>()

        override fun head(url: String, timeoutMs: Int): HttpHeadResult =
            HttpHeadResult(200, "application/json", 0)

        override fun get(url: String, rangeStart: Long?, rangeEnd: Long?, timeoutMs: Int): HttpGetResult {
            requested += url
            val body = routes[url] ?: return HttpGetResult(404, null, null)
            return HttpGetResult(200, "application/json", ByteArrayInputStream(body.toByteArray(Charsets.UTF_8)))
        }
    }
}
