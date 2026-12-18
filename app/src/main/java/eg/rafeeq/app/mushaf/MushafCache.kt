package eg.rafeeq.app.mushaf

import java.io.File
import java.io.RandomAccessFile

/**
 * Disk cache for Mushaf pages: validation, counting, repair detection.
 *
 * Port of the cache half of ~/workspace/rafeeq-phase1/src/utils/mushafCache.js
 * (getCachedMushafBlobUrl, isMushafPageCached, countCachedMushafPages,
 * clearMushafCache, isValidMushafSvg). The browser's Cache Storage becomes
 * plain files under [MushafDiskStore]; the validation rules are the same:
 *  - PNG: >= 3,000 bytes AND starts with the PNG magic. Anything else is
 *    corrupt/partial and is deleted, never shown.
 *  - SVG: >= [MushafConfig.MIN_SVG_BYTES] bytes, contains "<svg" and
 *    "</svg>". A truncated download is caught here and dropped.
 *
 * Phase 1 stored SVGs gzip-compressed to shrink ~397 MB to ~79 MB. On
 * native the same win comes free: the files are small text and the OS
 * page cache handles them; no compression step is added (keep the module
 * dependency-free and the files inspectable). If storage ever matters, add
 * GZIPOutputStream here behind the same validation — the file layout and
 * the [MushafPageFormat] enum already isolate the change to this file.
 */
class MushafCache(private val store: MushafFileStore) {

    /** A cached page that passed validation, or null (missing/corrupt). */
    fun cachedPage(page: Int): CachedPage? {
        // PNG first: a verified PNG is the printed page and outranks SVG.
        val png = store.pageFile(page, MushafPageFormat.PNG)
        if (isValidPng(png)) return CachedPage(page, MushafPageFormat.PNG, png)
        if (png.exists()) png.delete()
        val svg = store.pageFile(page, MushafPageFormat.SVG)
        if (isValidSvg(svg)) return CachedPage(page, MushafPageFormat.SVG, svg)
        if (svg.exists()) svg.delete()
        return null
    }

    fun isPageCached(page: Int): Boolean = cachedPage(page) != null

    /** Cheap completeness check: file exists and passes the format check. */
    fun isValidPng(file: File): Boolean {
        if (!file.isFile || file.length() < 3_000) return false
        return try {
            file.inputStream().use { stream ->
                val head = ByteArray(8)
                var read = 0
                while (read < 8) {
                    val n = stream.read(head, read, 8 - read)
                    if (n < 0) return false
                    read += n
                }
                MushafHttpClient.isPngMagic(head)
            }
        } catch (_: Exception) {
            false
        }
    }

    fun isValidSvg(file: File): Boolean {
        if (!file.isFile || file.length() < MushafConfig.MIN_SVG_BYTES) return false
        // Head + tail only, never the whole file: countCachedPages() runs
        // this over all 604 pages on every reader emit, and reading each
        // ~200 KB SVG in full made the loading line wait on ~120 MB of
        // text scanning. The checks are the same — «<svg» near the start,
        // «</svg>» at the end, minimum size above.
        return try {
            RandomAccessFile(file, "r").use { raf ->
                val len = raf.length()
                val chunk = minOf(len, 4096L).toInt()
                val head = ByteArray(chunk)
                raf.readFully(head)
                val tail = ByteArray(chunk)
                raf.seek(len - chunk)
                raf.readFully(tail)
                String(head, Charsets.UTF_8).contains("<svg") &&
                    String(tail, Charsets.UTF_8).contains("</svg>")
            }
        } catch (_: Exception) {
            false
        }
    }

    fun isValidSvgText(text: String): Boolean {
        val trimmed = text.trim()
        return trimmed.length >= MushafConfig.MIN_SVG_BYTES &&
            trimmed.contains("<svg") && trimmed.contains("</svg>")
    }

    /** Counts stored, valid pages (0..604). Port of countCachedMushafPages. */
    fun countCachedPages(): Int {
        var count = 0
        for (page in 1..MushafConfig.TOTAL_PAGES) {
            if (isPageCached(page)) count++
        }
        return count
    }

    /** Pages in [from]..[to] that are missing or corrupt — the repair list. */
    fun missingPages(from: Int, to: Int): List<Int> {
        val lo = from.coerceIn(1, MushafConfig.TOTAL_PAGES)
        val hi = to.coerceIn(lo, MushafConfig.TOTAL_PAGES)
        return (lo..hi).filter { !isPageCached(it) }
    }

    fun clear(): Boolean = store.clearAll()

    data class CachedPage(val page: Int, val format: MushafPageFormat, val file: File)
}
