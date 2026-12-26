package eg.rafeeq.app.mushaf

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.util.zip.CRC32
import java.util.zip.Inflater
import java.util.zip.InflaterInputStream

/**
 * Byte-range reader for the single Mushaf pages archive.
 *
 * ARCHIVE (Instinct, 2026-12-09 via Ahmed; URL supplied 2026-12-10):
 *  - https://files.quran.app/hafs/madani/zips/images_1280.zip
 *  - 79,693,437 bytes, application/zip, last-modified 20 Oct 2024,
 *    accept-ranges: bytes. HEAD returns 200; a range request returns 206
 *    (verified live by the parent agent, 2026-12-10 — this file trusts
 *    those values and re-checks them at runtime, it does not re-probe
 *    them at build time).
 *  - One ZIP, NOT one image per page: each page is a DEFLATE-compressed
 *    entry inside the archive. A page is fetched with a single HTTP
 *    Range request for exactly that entry's stored bytes, then raw-deflate
 *    inflated (no ZIP central directory is ever downloaded, the whole
 *    79 MB archive is never downloaded).
 *
 * OFFSETS: the byte range of every entry lives in the bundled asset
 * `app/src/main/assets/data/mushaf-page-offsets.json` (619 entries: 604
 * pages + 15 extras), parsed by [MushafArchiveTable.parse]. Pages are
 * NOT in numeric order inside the archive (page 1 starts at 9,540,699,
 * page 604 at 12,821,460) — an offset is NEVER computed by
 * multiplication; it is always looked up in the table. [MushafArchiveTable]
 * refuses a table whose archive URL / total bytes / page coverage does
 * not match [MushafConfig], so a stale or wrong table cannot silently
 * serve the wrong pages.
 *
 * PIPELINE (every fetch): HEAD the archive once per process and require
 * Content-Length == 79,693,437 -> Range GET `bytes=start..start+length-1`
 * expecting 206 -> read exactly `length` stored bytes -> inflate
 * (method 8 = raw deflate, `Inflater(true)`; method 0 = stored,
 * passthrough) -> check the inflated size against the table -> CRC32
 * against the table -> PNG magic (pages) / SQLite magic (DB) -> write
 * atomically (tmp file + rename) through the [MushafFileStore] seam.
 * Any failure returns a [PageFetch.Failed] / [DbFetch.Failed] with a
 * specific [ArchiveError]; the caller (see [MushafDownloader]) falls
 * back to SVG. A 200 response to a Range request is treated as a
 * failure WITHOUT reading the body: a 200 here would be the whole
 * 79 MB archive, and reading it would be a 79 MB mistake.
 *
 * AYAHINFO: the same archive also contains the coordinate DB
 * `databases/ayahinfo_1280.db` (start 76,348,289, stored 2,228,770
 * bytes, CRC32 1f2e33f0, uncompressed 5,926,912) — fetched by
 * [fetchAyahinfoDb] with the identical pipeline. BUT the DB's schema
 * does NOT match [MushafAyahinfo.SqliteAyahinfoStore] (see that file:
 * the real DB has one table, `glyphs`, not the four tables the store
 * queries), so the download stays gated there until a `glyphs` adapter
 * is written. This class fetches and verifies the bytes; it does not
 * decide that the store may use them.
 *
 * No Android imports, no new dependencies: HTTP is [MushafHttp], files
 * are java.io.File, inflate/CRC are java.util.zip. Unit-testable on the
 * JVM with a fake [MushafHttp] and a temp-dir store.
 */
class MushafArchive(
    private val http: MushafHttp,
    private val store: MushafFileStore,
    private val table: MushafArchiveTable
) {

    /** One entry of the offsets table. `page` is null for non-page entries. */
    data class ArchiveEntry(
        val page: Int?,
        val name: String,
        /** First byte of the entry payload (local header already skipped). */
        val start: Long,
        /** Stored (compressed) byte count — the exact Range length to ask for. */
        val length: Long,
        /** ZIP method: 0 = stored, 8 = deflate. */
        val method: Int,
        /** CRC32 of the UNCOMPRESSED bytes, as an unsigned 32-bit value. */
        val crc32: Long,
        /** Uncompressed byte count. */
        val uncompressed: Long
    )

    /** Why an archive fetch failed. Every case falls back to SVG upstream. */
    sealed interface ArchiveError {
        /** Transport failure (no network, timeout, HEAD/GET threw). */
        data class NoNetwork(val detail: String) : ArchiveError
        /** HEAD did not prove this is the 79,693,437-byte archive. */
        data class ArchiveMismatch(val detail: String) : ArchiveError
        /** Range GET returned a non-206 status (other than the 200 case below). */
        data class HttpStatus(val status: Int) : ArchiveError
        /** Range GET returned 200 (full body) instead of 206 — never read. */
        data class UnexpectedFullBody(val detail: String) : ArchiveError
        /** The ranged body ended before `length` bytes. */
        data class ShortBody(val expected: Long, val got: Long) : ArchiveError
        /** Inflated bytes are not `uncompressed` long. */
        data class DecompressedSizeMismatch(val expected: Long, val got: Long) : ArchiveError
        /** CRC32 of the inflated bytes does not match the table. */
        data class CrcMismatch(val entry: String, val expectedHex: String, val actualHex: String) : ArchiveError
        /** Magic check failed (not a PNG / not SQLite). */
        data class BadMagic(val entry: String, val expected: String) : ArchiveError
        /** ZIP method other than 0 (stored) / 8 (deflate). */
        data class UnsupportedMethod(val method: Int) : ArchiveError
        /** Inflate threw, or the atomic write failed. */
        data class IoError(val detail: String) : ArchiveError
        /** No table entry for the requested page / name. */
        data object EntryMissing : ArchiveError
    }

    sealed interface PageFetch {
        data class Ready(val file: File) : PageFetch
        data class Failed(val error: ArchiveError) : PageFetch
    }

    sealed interface DbFetch {
        data class Downloaded(val file: File) : DbFetch
        data class Failed(val error: ArchiveError) : DbFetch
    }

    /** True once a HEAD has proven this process is talking to the right archive. */
    @Volatile
    private var archiveVerified: Boolean = false

    /** Table lookup for a page — null when the table has no such page. */
    fun pageEntry(page: Int): ArchiveEntry? = table.pagesByNumber[page]

    /** The ayahinfo DB entry inside the archive, looked up by name. */
    fun ayahinfoEntry(): ArchiveEntry? = table.ayahinfoEntry

    /**
     * Fetches one page PNG from the archive (Range GET + inflate + CRC +
     * PNG magic) and stores it as the page's `.png` cache entry — the same
     * entry a probe-verified per-page PNG would use, so [MushafCache]
     * validates it with the same rule. Returns [PageFetch.Failed] (never
     * throws) on any failure; the caller falls back to SVG.
     */
    fun fetchPage(page: Int, timeoutMs: Int = 30_000): PageFetch {
        val entry = pageEntry(page) ?: return PageFetch.Failed(ArchiveError.EntryMissing)
        verifyArchive()?.let { return PageFetch.Failed(it) }
        return when (val bytes = fetchEntryBytes(entry, timeoutMs)) {
            is EntryBytes.Failed -> PageFetch.Failed(bytes.error)
            is EntryBytes.Ok -> {
                if (!MushafHttpClient.isPngMagic(bytes.bytes)) {
                    return PageFetch.Failed(ArchiveError.BadMagic(entry.name, "PNG"))
                }
                val target = store.pageFile(page, MushafPageFormat.PNG)
                if (!writeAtomically(target, bytes.bytes)) {
                    return PageFetch.Failed(ArchiveError.IoError("write failed: ${target.path}"))
                }
                PageFetch.Ready(target)
            }
        }
    }

    /**
     * Fetches `databases/ayahinfo_1280.db` from the archive with the same
     * pipeline (Range GET + inflate + CRC + SQLite magic) and stores it
     * as [MushafFileStore.ayahinfoFile] for [width]. The DB's native width
     * is 1280 ([MushafConfig.ARCHIVE_IMAGE_WIDTH]); pass that width unless
     * the caller has a reason not to. This verifies and stores the BYTES
     * only — whether the store may USE the file is decided by
     * [MushafAyahinfo] (schema gate, see that file).
     */
    fun fetchAyahinfoDb(
        width: Int = MushafConfig.ARCHIVE_IMAGE_WIDTH,
        timeoutMs: Int = 60_000,
        /**
         * Bytes read so far and the entry's stored length, called from the downloading thread as it goes (main,
         * 25 Dec: the reader needs a real progress line, not a sentence that says nothing). Optional, so every
         * existing caller keeps its behaviour.
         */
        onProgress: ((read: Long, total: Long) -> Unit)? = null
    ): DbFetch {
        val entry = ayahinfoEntry() ?: return fail(ArchiveError.EntryMissing)
        verifyArchive()?.let { return fail(it) }
        return when (val bytes = fetchEntryBytes(entry, timeoutMs, onProgress)) {
            is EntryBytes.Failed -> fail(bytes.error)
            is EntryBytes.Ok -> {
                if (!MushafHttpClient.isSqliteMagic(bytes.bytes)) {
                    return fail(ArchiveError.BadMagic(entry.name, "SQLite format 3"))
                }
                val target = store.ayahinfoFile(width)
                if (!writeAtomically(target, bytes.bytes)) {
                    return fail(ArchiveError.IoError("write failed: ${target.path}"))
                }
                DbFetch.Downloaded(target)
            }
        }
    }

    /**
     * A failed ayahinfo fetch, logged on its way out (main, 25 Dec).
     *
     * The emulator run showed `ayahinfo_bytes = 0` after twelve attempts and said nothing else: the error was built,
     * returned and dropped, so the only way to tell a missing entry from a 200-instead-of-206 was to read the source.
     * Every failure now leaves one line in logcat with the archive's own reason, and the reader shows the same reason
     * instead of a bare "needs the internet".
     */
    private fun fail(error: ArchiveError): DbFetch.Failed {
        android.util.Log.w("MushafArchive", "ayahinfo fetch failed: $error")
        return DbFetch.Failed(error)
    }

    /**
     * HEADs the archive and requires proof it is the 79,693,437-byte ZIP:
     * 2xx status, Content-Length present and equal to
     * [MushafConfig.PAGES_ARCHIVE_TOTAL_BYTES], content-type absent or
     * containing "zip". Returns null on success (and remembers it for
     * the process), or the [ArchiveError] that stopped it. A failure is
     * NOT remembered: the next fetch retries the HEAD (cheap, and a
     * transient network loss must not disable the archive for the
     * process).
     */
    private fun verifyArchive(): ArchiveError? {
        if (archiveVerified) return null
        val head = try {
            http.head(MushafConfig.PAGES_ARCHIVE_URL, timeoutMs = 10_000)
        } catch (_: Exception) {
            return ArchiveError.NoNetwork("HEAD ${MushafConfig.PAGES_ARCHIVE_URL} threw")
        }
        if (head.status == -1) return ArchiveError.NoNetwork("HEAD failed (transport)")
        if (head.status !in 200..299) return ArchiveError.HttpStatus(head.status)
        val length = head.contentLength
            ?: return ArchiveError.ArchiveMismatch("HEAD returned no Content-Length")
        if (length != MushafConfig.PAGES_ARCHIVE_TOTAL_BYTES) {
            return ArchiveError.ArchiveMismatch(
                "Content-Length $length != ${MushafConfig.PAGES_ARCHIVE_TOTAL_BYTES} — " +
                    "a different archive, refusing it"
            )
        }
        val contentType = head.contentType
        if (contentType != null && !contentType.lowercase().contains("zip")) {
            return ArchiveError.ArchiveMismatch("content-type $contentType is not a ZIP")
        }
        archiveVerified = true
        return null
    }

    private sealed interface EntryBytes {
        data class Ok(val bytes: ByteArray) : EntryBytes
        data class Failed(val error: ArchiveError) : EntryBytes
    }

    /**
     * Range-GETs one table entry and returns its verified UNCOMPRESSED
     * bytes: expects 206, reads exactly [ArchiveEntry.length] stored
     * bytes, inflates (method 8 raw deflate / method 0 passthrough),
     * checks inflated size and CRC32 against the table. A 200 response
     * is refused WITHOUT reading the stream — a 200 to a Range request
     * would be the whole 79 MB archive.
     */
    private fun fetchEntryBytes(
        entry: ArchiveEntry,
        timeoutMs: Int,
        onProgress: ((Long, Long) -> Unit)? = null
    ): EntryBytes {
        if (entry.length <= 0) {
            return EntryBytes.Failed(ArchiveError.IoError("zero-length entry: ${entry.name}"))
        }
        if (entry.method != 0 && entry.method != 8) {
            return EntryBytes.Failed(ArchiveError.UnsupportedMethod(entry.method))
        }
        val res = try {
            http.get(
                MushafConfig.PAGES_ARCHIVE_URL,
                rangeStart = entry.start,
                rangeEnd = entry.start + entry.length - 1,
                timeoutMs = timeoutMs
            )
        } catch (e: IOException) {
            return EntryBytes.Failed(ArchiveError.NoNetwork("GET threw: ${e.message}"))
        } catch (_: Exception) {
            return EntryBytes.Failed(ArchiveError.NoNetwork("GET threw"))
        }
        if (res.status == 200) {
            // Full body, not a range: close it unread. Reading it would
            // download the whole 79 MB archive for one page.
            try { res.stream?.close() } catch (_: Exception) { }
            return EntryBytes.Failed(
                ArchiveError.UnexpectedFullBody(
                    "server answered 200 to Range bytes=${entry.start}..${entry.start + entry.length - 1}"
                )
            )
        }
        if (res.status != 206) return EntryBytes.Failed(ArchiveError.HttpStatus(res.status))
        val stream = res.stream
            ?: return EntryBytes.Failed(ArchiveError.NoNetwork("206 with no body"))
        val compressed: ByteArray
        try {
            stream.use {
                val read = readExactly(it, entry.length, onProgress)
                if (!read.complete) {
                    return EntryBytes.Failed(
                        ArchiveError.ShortBody(entry.length, read.bytes.size.toLong())
                    )
                }
                compressed = read.bytes
            }
        } catch (_: Exception) {
            return EntryBytes.Failed(ArchiveError.IoError("read failed: ${entry.name}"))
        }
        if (compressed.size.toLong() != entry.length) {
            return EntryBytes.Failed(
                ArchiveError.ShortBody(entry.length, compressed.size.toLong())
            )
        }
        val raw: ByteArray = try {
            inflate(entry, compressed)
        } catch (_: Exception) {
            return EntryBytes.Failed(ArchiveError.IoError("inflate failed: ${entry.name}"))
        }
        if (raw.size.toLong() != entry.uncompressed) {
            return EntryBytes.Failed(
                ArchiveError.DecompressedSizeMismatch(entry.uncompressed, raw.size.toLong())
            )
        }
        val crc = CRC32().apply { update(raw) }.value
        if (crc != entry.crc32) {
            return EntryBytes.Failed(
                ArchiveError.CrcMismatch(
                    entry.name,
                    entry.crc32.toString(16).padStart(8, '0'),
                    crc.toString(16).padStart(8, '0')
                )
            )
        }
        return EntryBytes.Ok(raw)
    }

    /** Reads up to [length] bytes; [ReadResult.complete] is false when the stream ended early. */
    private data class ReadResult(val bytes: ByteArray, val complete: Boolean)

    private fun readExactly(
        stream: InputStream,
        length: Long,
        onProgress: ((Long, Long) -> Unit)? = null
    ): ReadResult {
        val out = ByteArrayOutputStream(length.coerceAtMost(8_000_000L).toInt())
        val buf = ByteArray(8192)
        var remaining = length
        var lastReport = 0L
        while (remaining > 0) {
            val want = minOf(buf.size.toLong(), remaining).toInt()
            val n = stream.read(buf, 0, want)
            if (n < 0) return ReadResult(out.toByteArray(), complete = false)
            out.write(buf, 0, n)
            remaining -= n
            // Reported in ~64 KB steps rather than per 8 KB read: the reader redraws a progress line from this, and
            // a callback per socket read would be hundreds of state writes for one download.
            val read = length - remaining
            if (onProgress != null && read - lastReport >= 65_536L) {
                lastReport = read
                onProgress(read, length)
            }
        }
        onProgress?.invoke(length, length)
        return ReadResult(out.toByteArray(), complete = true)
    }

    /** Raw-deflate inflate for method 8 (`Inflater(true)` = nowrap); method 0 passes through. */
    private fun inflate(entry: ArchiveEntry, compressed: ByteArray): ByteArray {
        if (entry.method == 0) return compressed
        val inflater = Inflater(true)
        try {
            return InflaterInputStream(ByteArrayInputStream(compressed), inflater).use {
                it.readBytes()
            }
        } finally {
            inflater.end()
        }
    }

    /** Temp file + rename, so a failed/interrupted write never leaves a partial page/DB. */
    private fun writeAtomically(target: File, bytes: ByteArray): Boolean {
        var tmp: File? = null
        return try {
            target.parentFile?.mkdirs()
            val pending = File.createTempFile("mushaf-", ".tmp", target.parentFile)
            tmp = pending
            FileOutputStream(pending).use { it.write(bytes) }
            pending.renameTo(target)
        } catch (_: Exception) {
            false
        } finally {
            tmp?.delete()
        }
    }
}

/**
 * The parsed offsets table (`mushaf-page-offsets.json` asset).
 *
 * The JSON shape is fixed: top-level `archive` (URL), `bytes` (total),
 * `entries` (count) and a `pages` array of 619 objects
 * (`page` = 1..604 or null, `name`, `start`, `length`, `method`,
 * `crc32` hex, `uncompressed`). Parsing is hand-rolled for this fixed
 * shape — same dependency-free rule as [MushafAyahinfo.parsePageAyahs]
 * (no Moshi / Gson / kotlinx-serialization added): the file is read
 * once at module build and a bad table is a fail-closed null, never a
 * guessed offset.
 *
 * [parse] refuses a table that does not match [MushafConfig]: wrong
 * archive URL, wrong total bytes, wrong entry count, or pages 1..604
 * not all present exactly once. A refused table means no archive at
 * all (the reader keeps SVG), never a half-wired archive.
 */
class MushafArchiveTable private constructor(
    val archiveUrl: String,
    val totalBytes: Long,
    val entries: List<MushafArchive.ArchiveEntry>
) {
    /** Pages 1..604 by number — the only lookup the image path uses. */
    val pagesByNumber: Map<Int, MushafArchive.ArchiveEntry> =
        entries.mapNotNull { e -> e.page?.let { it to e } }.toMap()

    /** The ayahinfo DB entry, looked up by exact name. */
    val ayahinfoEntry: MushafArchive.ArchiveEntry? =
        entries.firstOrNull { it.name == MushafConfig.AYAHINFO_ARCHIVE_ENTRY }

    companion object {
        fun parse(json: String): MushafArchiveTable? {
            return try {
                val archive = stringField(json, "archive") ?: return null
                val bytes = longField(json, "bytes") ?: return null
                val count = longField(json, "entries") ?: return null
                if (archive != MushafConfig.PAGES_ARCHIVE_URL) return null
                if (bytes != MushafConfig.PAGES_ARCHIVE_TOTAL_BYTES) return null
                val pagesStart = json.indexOf("\"pages\"")
                if (pagesStart < 0) return null
                val open = json.indexOf('[', pagesStart)
                if (open < 0) return null
                val close = findMatchingBracket(json, open) ?: return null
                val arrayText = json.substring(open + 1, close)
                val parsed = splitObjects(arrayText).mapNotNull { parseEntry(it) }
                if (parsed.size.toLong() != count) return null
                if (parsed.size != 619) return null
                val numbered = parsed.mapNotNull { it.page }
                if (numbered.size != MushafConfig.TOTAL_PAGES) return null
                if (numbered.toSet() != (1..MushafConfig.TOTAL_PAGES).toSet()) return null
                if (parsed.none { it.name == MushafConfig.AYAHINFO_ARCHIVE_ENTRY }) return null
                MushafArchiveTable(archive, bytes, parsed)
            } catch (_: Exception) {
                null
            }
        }

        private fun parseEntry(obj: String): MushafArchive.ArchiveEntry? {
            val name = stringField(obj, "name") ?: return null
            val start = longField(obj, "start") ?: return null
            val length = longField(obj, "length") ?: return null
            val method = longField(obj, "method")?.toInt() ?: return null
            val crcHex = stringField(obj, "crc32") ?: return null
            val crc = crcHex.toLongOrNull(16) ?: return null
            val uncompressed = longField(obj, "uncompressed") ?: return null
            val page = nullableIntField(obj, "page")
            return MushafArchive.ArchiveEntry(
                page = page, name = name, start = start, length = length,
                method = method, crc32 = crc, uncompressed = uncompressed
            )
        }

        /** Splits the top-level `{...}` objects of an array body (no nested objects inside). */
        private fun splitObjects(arrayText: String): List<String> {
            val out = mutableListOf<String>()
            var depth = 0
            var objStart = -1
            var i = 0
            while (i < arrayText.length) {
                when (arrayText[i]) {
                    '{' -> {
                        if (depth == 0) objStart = i
                        depth++
                    }
                    '}' -> {
                        depth--
                        if (depth == 0 && objStart >= 0) {
                            out += arrayText.substring(objStart, i + 1)
                            objStart = -1
                        }
                    }
                }
                i++
            }
            return out
        }

        /** Index of the `]` matching the `[` at [open] (strings hold no brackets in this file). */
        private fun findMatchingBracket(text: String, open: Int): Int? {
            var depth = 0
            var i = open
            while (i < text.length) {
                when (text[i]) {
                    '[' -> depth++
                    ']' -> {
                        depth--
                        if (depth == 0) return i
                    }
                }
                i++
            }
            return null
        }

        private fun stringField(obj: String, key: String): String? {
            val idx = obj.indexOf("\"$key\"")
            if (idx < 0) return null
            val colon = obj.indexOf(':', idx + key.length + 2)
            if (colon < 0) return null
            val quote = obj.indexOf('"', colon + 1)
            if (quote < 0) return null
            val end = obj.indexOf('"', quote + 1)
            if (end < 0) return null
            return obj.substring(quote + 1, end)
        }

        private fun longField(obj: String, key: String): Long? {
            val idx = obj.indexOf("\"$key\"")
            if (idx < 0) return null
            val colon = obj.indexOf(':', idx + key.length + 2)
            if (colon < 0) return null
            val num = obj.substring(colon + 1).trimStart()
                .takeWhile { it.isDigit() || it == '-' }
            return num.toLongOrNull()
        }

        /** An int field whose value may be JSON null (extras have `"page": null`). */
        private fun nullableIntField(obj: String, key: String): Int? {
            val idx = obj.indexOf("\"$key\"")
            if (idx < 0) return null
            val colon = obj.indexOf(':', idx + key.length + 2)
            if (colon < 0) return null
            val rest = obj.substring(colon + 1).trimStart()
            if (rest.startsWith("null")) return null
            return rest.takeWhile { it.isDigit() || it == '-' }.toIntOrNull()
        }
    }
}
