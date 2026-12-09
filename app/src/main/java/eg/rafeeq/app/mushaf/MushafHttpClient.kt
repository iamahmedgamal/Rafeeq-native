package eg.rafeeq.app.mushaf

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Production [MushafHttp] over java.net.HttpURLConnection — the native
 * repo's HTTP convention (no OkHttp in the dependency set, and none is
 * added here). Follows redirects, sends a plain browser UA (several of
 * these hosts answer 403 to an empty UA), and never logs bodies.
 */
class MushafHttpClient(
    private val userAgent: String = "Rafeeq-Mushaf/1.0 (Android)"
) : MushafHttp {

    override fun head(url: String, timeoutMs: Int): HttpHeadResult {
        var conn: HttpURLConnection? = null
        return try {
            conn = open(url, "HEAD", timeoutMs)
            val status = conn.responseCode
            HttpHeadResult(
                status = status,
                contentType = conn.contentType,
                contentLength = conn.contentLengthLong.takeIf { it >= 0 }
            )
        } catch (_: IOException) {
            HttpHeadResult(status = -1, contentType = null, contentLength = null)
        } finally {
            conn?.disconnect()
        }
    }

    override fun get(
        url: String,
        rangeStart: Long?,
        rangeEnd: Long?,
        timeoutMs: Int
    ): HttpGetResult {
        val conn = open(url, "GET", timeoutMs)
        if (rangeStart != null) {
            val end = rangeEnd?.let { "-$it" } ?: ""
            conn.setRequestProperty("Range", "bytes=$rangeStart$end")
        }
        val status = try {
            conn.responseCode
        } catch (e: IOException) {
            conn.disconnect()
            throw e
        }
        if (status !in 200..299) {
            // Drain the error body so the connection can be reused, then close.
            try { conn.errorStream?.close() } catch (_: IOException) { }
            conn.disconnect()
            return HttpGetResult(status = status, contentType = null, stream = null)
        }
        val stream = try {
            conn.inputStream
        } catch (e: IOException) {
            conn.disconnect()
            throw e
        }
        // The stream owns the connection: closing it must disconnect. Wrap so
        // callers cannot leak the connection by forgetting.
        val owned = object : java.io.FilterInputStream(stream) {
            override fun close() {
                try { super.close() } finally { conn.disconnect() }
            }
        }
        return HttpGetResult(status = status, contentType = conn.contentType, stream = owned)
    }

    private fun open(url: String, method: String, timeoutMs: Int): HttpURLConnection {
        val conn = URL(url).openConnection() as HttpURLConnection
        conn.requestMethod = method
        conn.connectTimeout = timeoutMs
        conn.readTimeout = timeoutMs
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("User-Agent", userAgent)
        conn.setRequestProperty("Accept", "*/*")
        return conn
    }

    companion object {
        /** PNG magic bytes: 89 50 4E 47 0D 0A 1A 0A. */
        val PNG_MAGIC: ByteArray = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A
        )

        /** SQLite header: "SQLite format 3\0". */
        val SQLITE_MAGIC: ByteArray = "SQLite format 3\u0000".toByteArray(Charsets.US_ASCII)

        /** True when [bytes] starts with the PNG magic. Port of isRealPngResponse. */
        fun isPngMagic(bytes: ByteArray): Boolean {
            if (bytes.size < PNG_MAGIC.size) return false
            return PNG_MAGIC.indices.all { bytes[it] == PNG_MAGIC[it] }
        }

        /** True when [bytes] starts with the SQLite header. */
        fun isSqliteMagic(bytes: ByteArray): Boolean {
            if (bytes.size < SQLITE_MAGIC.size) return false
            return SQLITE_MAGIC.indices.all { bytes[it] == SQLITE_MAGIC[it] }
        }

        /** True when [contentType] is an image/png content type (not a 200-with-HTML catch-all). */
        fun isPngContentType(contentType: String?): Boolean =
            contentType?.lowercase()?.contains("image/png") == true
    }
}

/**
 * Plain disk layout under one root dir (the app passes
 * context.filesDir/mushaf or the cache dir; pages are user data, so filesDir
 * is the right home — they must survive a cache clear).
 *
 *   <root>/pages/001.svg | 001.png … 604.svg
 *   <root>/ayahinfo/ayahinfo_1260.db …
 */
class MushafDiskStore(private val root: File) : MushafFileStore {

    override fun pageFile(page: Int, format: MushafPageFormat): File {
        val dir = File(root, "pages").apply { mkdirs() }
        return File(dir, "${MushafConfig.pad3(page)}.${format.extension}")
    }

    override fun ayahinfoFile(width: Int): File {
        val dir = File(root, "ayahinfo").apply { mkdirs() }
        return File(dir, "ayahinfo_$width.db")
    }

    override fun listPageFiles(): List<File> {
        val dir = File(root, "pages")
        if (!dir.isDirectory) return emptyList()
        return dir.listFiles()?.filter { it.isFile }?.sortedBy { it.name } ?: emptyList()
    }

    override fun clearAll(): Boolean {
        val pages = File(root, "pages")
        val db = File(root, "ayahinfo")
        pages.deleteRecursively()
        db.deleteRecursively()
        return listPageFiles().isEmpty()
    }
}
