package eg.rafeeq.app.core

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.BufferedInputStream
import java.io.IOException
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.concurrent.CopyOnWriteArrayList

/**
 * The seam against a real socket, not a fake: the defect this guards against was a composed URL that never
 * reached any server at all, so the test has to watch which server answers.
 *
 * A plain [ServerSocket] speaks the HTTP here rather than a JDK server class: `com.sun.net.httpserver` lives in
 * a JDK module the Android unit-test classpath does not carry, and the dependency set has no mock web server
 * (junit and org.json only), so a test built on either could never compile or run. What the client needs is one
 * request answered on a real port, which is all this does: read the request line and headers, drain the body,
 * write the body back, close.
 */
class AndroidHttpTest {
    private class Server(private val body: String) {
        val seen = CopyOnWriteArrayList<String>()
        val seenBodies = CopyOnWriteArrayList<String>()
        private val socket = ServerSocket(0, 8, InetAddress.getByName("127.0.0.1"))
        @Volatile private var running = true

        init {
            Thread({
                while (running) {
                    val client = try { socket.accept() } catch (e: IOException) { break }
                    try {
                        client.use { serve(it) }
                    } catch (e: IOException) {
                        // The client hung up before the answer went out; the next request still gets served.
                    }
                }
            }, "test-http-${socket.localPort}").apply { isDaemon = true }.start()
        }

        private fun serve(client: Socket) {
            val input = BufferedInputStream(client.getInputStream())
            val requestLine = readLine(input) ?: return
            seen += requestLine.split(' ').getOrNull(1).orEmpty()

            var contentLength = 0
            while (true) {
                val header = readLine(input) ?: break
                if (header.isEmpty()) break
                if (header.startsWith("content-length:", ignoreCase = true)) {
                    contentLength = header.substringAfter(':').trim().toIntOrNull() ?: 0
                }
            }

            // Drain the request body before answering: the client is still writing it, and a server that answers
            // first can leave that write stuck in a buffer it is not reading.
            val received = StringBuilder()
            var remaining = contentLength
            while (remaining > 0) {
                val byte = input.read()
                if (byte < 0) break
                received.append(byte.toChar())
                remaining--
            }
            if (received.isNotEmpty()) seenBodies += received.toString()

            val bytes = body.toByteArray(Charsets.UTF_8)
            val head = "HTTP/1.1 200 OK\r\n" +
                "Content-Type: application/json; charset=utf-8\r\n" +
                "Content-Length: ${bytes.size}\r\n" +
                "Connection: close\r\n\r\n"
            val out = client.getOutputStream()
            out.write(head.toByteArray(Charsets.ISO_8859_1))
            out.write(bytes)
            out.flush()
        }

        /** One CRLF-terminated line, or null once the stream ends without one. */
        private fun readLine(input: InputStream): String? {
            val line = StringBuilder()
            while (true) {
                val byte = input.read()
                if (byte < 0) return if (line.isEmpty()) null else line.toString()
                if (byte == '\n'.code) return line.toString().trimEnd('\r')
                line.append(byte.toChar())
            }
        }

        val base: String get() = "http://127.0.0.1:${socket.localPort}"

        fun stop() {
            running = false
            try { socket.close() } catch (e: IOException) { /* already closed */ }
        }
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
            // The point of the test is that the body leaves the client at all, so assert it arrived, not just
            // that the path was hit.
            assertEquals(1, server.seenBodies.size)
            assertEquals(1, JSONObject(server.seenBodies.first()).getInt("a"))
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
