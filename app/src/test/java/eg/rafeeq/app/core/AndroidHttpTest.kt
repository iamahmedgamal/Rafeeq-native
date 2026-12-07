package eg.rafeeq.app.core

import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetSocketAddress

/**
 * The seam against a real socket, not a fake: the defect this guards against was a composed URL that never
 * reached any server at all, so the test has to watch which server answers.
 */
class AndroidHttpTest {
    private class Server(val body: String) {
        val seen = mutableListOf<String>()
        val http: HttpServer = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
            createContext("/") { ex ->
                seen += ex.requestURI.toString()
                val bytes = body.toByteArray(Charsets.UTF_8)
                ex.sendResponseHeaders(200, bytes.size.toLong())
                ex.responseBody.use { it.write(bytes) }
            }
            start()
        }
        val base: String get() = "http://127.0.0.1:${http.address.port}"
        fun stop() = http.stop(0)
    }

    @Test
    fun aRelativePathGoesToTheBase() = runBlocking {
        val server = Server("""{"from":"base"}""")
        try {
            val http = AndroidHttp(server.base)
            val body = http.getJson("/api/today")
            assertNotNull("the base never answered", body)
            assertEquals("base", body?.optString("from"))
            assertEquals(listOf("/api/today"), server.seen)
        } finally {
            server.stop()
        }
    }

    @Test
    fun anAbsoluteUrlGoesWhereItPointsAndNotToTheBase() = runBlocking {
        val base = Server("""{"from":"base"}""")
        val other = Server("""{"from":"other"}""")
        try {
            val http = AndroidHttp(base.base)
            val body = http.getJson(other.base + "/v1/page/3/quran-uthmani")
            assertEquals("other", body?.optString("from"))
            assertEquals(listOf("/v1/page/3/quran-uthmani"), other.seen)
            assertTrue("the base server was touched for an absolute URL: ${base.seen}", base.seen.isEmpty())
        } finally {
            base.stop()
            other.stop()
        }
    }

    @Test
    fun thePostBodyStillGoesOut() = runBlocking {
        val server = Server("""{"ok":true}""")
        try {
            val http = AndroidHttp(server.base)
            val body = http.postJson("/api/echo", JSONObject("""{"a":1}"""))
            assertEquals(true, body?.optBoolean("ok"))
            assertEquals(listOf("/api/echo"), server.seen)
        } finally {
            server.stop()
        }
    }

    @Test
    fun bytesComeBackWhole() = runBlocking {
        val server = Server("PNGDATA")
        try {
            val http = AndroidHttp(server.base)
            val bytes = http.getBytes(server.base + "/pages/page_003.png")
            assertEquals("PNGDATA", String(bytes ?: ByteArray(0), Charsets.UTF_8))
            assertEquals(listOf("/pages/page_003.png"), server.seen)
        } finally {
            server.stop()
        }
    }
}
