package eg.rafeeq.app.mushaf

import java.io.File
import java.io.FileOutputStream

/**
 * Downloads Mushaf pages: one page at a time (the live SVG path), a whole
 * range, or a repair sweep over missing/partial pages.
 *
 * Port of downloadMushafRange / fetchAndCacheMushafPage in
 * ~/workspace/rafeeq-phase1/src/utils/mushafCache.js, adapted to the
 * reference app's architecture (whole-edition ZIP once + per-page repair
 * workers) and to the verification reality:
 *  - There is NO verified whole-edition ZIP to download once (the
 *    files.quran.app ZIP pattern 404s on every width). So "whole edition"
 *    here means a range download of the 604 verified SVG pages, resumable
 *    and skip-cached — and the day a PNG ZIP URL verifies, [downloadEditionZip]
 *    is the one function that switches on: probe it, download, unzip,
 *    validate each page (PNG magic), and the per-page path below becomes
 *    the repair worker.
 *  - Per-page repair is the same idea as the reference app's
 *    MissingPageDownloadWorker / PartialPageCheckingWorker: a page that is
 *    missing or fails validation is re-fetched (up to [attempts]); a page
 *    that is already valid is never re-downloaded.
 *
 * BYTE-RANGE ARCHIVE — WIRED 2026-12-10 (Instinct via Ahmed):
 * the archive URL and the per-page byte-offset table are now in the
 * repo ([MushafConfig.PAGES_ARCHIVE_URL], asset
 * `data/mushaf-page-offsets.json`), and [MushafArchive] implements the
 * fetch. [fetchPage] tries the archive FIRST (after the disk cache):
 * HEAD the archive, require Content-Length == 79,693,437, Range-GET
 * each page expecting 206, raw-deflate inflate, CRC32 + PNG-magic
 * validation, stored as the page's .png entry. Any archive failure
 * falls through to the probe-verified per-page PNG branch, then to the
 * live SVG path below — the SVG branch stays as the fallback for any
 * page the archive cannot serve. Do NOT confuse this archive with the
 * files.quran.app ZIPs in [downloadEditionZip] (404) or the 466 MB .ai
 * ZIP (desktop conversion only).
 *
 * Automation hook (Ahmed, 2026-12-09 19:41 EET — free automations welcome):
 * [repairMissing] is written to be called from a periodic background worker
 * (e.g. WorkManager, free AndroidX, Play-safe) on Wi-Fi while charging:
 * it repairs partial pages and prefetches the next juz silently, so the
 * reader never waits on the network. The worker itself lives outside this
 * module; this function is the unit it calls. No automation runs unless
 * the caller invokes it — nothing here downloads on its own.
 */
class MushafDownloader(
    private val http: MushafHttp,
    private val source: MushafPageSource,
    private val cache: MushafCache,
    private val store: MushafFileStore
) {
    data class Progress(
        val done: Int,
        val total: Int,
        val currentPage: Int,
        val failed: Int,
        val skipped: Int
    )

    data class RunResult(
        val done: Int,
        val total: Int,
        val failed: Int,
        val skipped: Int,
        val failedPages: List<Int>
    )

    /**
     * Downloads one page. Order: disk cache -> byte-range archive PNG
     * (when wired) -> probe-verified per-page PNG -> live SVG. Any
     * archive failure falls through silently to the next source; only
     * the SVG branch failing too means the page is unavailable.
     */
    fun fetchPage(page: Int, probe: MushafPageSource.PngProbeResult): FetchResult {
        require(page in 1..MushafConfig.TOTAL_PAGES) { "page out of range: $page" }
        cache.cachedPage(page)?.let {
            return FetchResult(page, it.format, it.file, fromCache = true)
        }
        // Byte-range archive PNG first (wired 2026-12-10): a verified
        // 1280x2071 printed page. A Failed result falls through — the
        // archive is a source, not a gate; SVG below still serves.
        when (val archived = source.fetchArchivePage(page)) {
            is MushafArchive.PageFetch.Ready -> {
                if (cache.isValidPng(archived.file)) {
                    return FetchResult(page, MushafPageFormat.PNG, archived.file, fromCache = false)
                }
                archived.file.delete()
            }
            is MushafArchive.PageFetch.Failed -> {
                // Fall through to the probe-PNG branch, then SVG.
            }
            null -> {
                // No archive wired — probe-PNG branch, then SVG.
            }
        }
        // PNG first, only on a verified probe — exactly the Phase 1 rule.
        val pngUrl = source.pngPageUrl(page, probe)
        if (pngUrl != null) {
            val pngFile = store.pageFile(page, MushafPageFormat.PNG)
            if (downloadToFile(pngUrl, pngFile) && cache.isValidPng(pngFile)) {
                return FetchResult(page, MushafPageFormat.PNG, pngFile, fromCache = false)
            }
            pngFile.delete()
        }
        // Live SVG path (verified 2026-12-09): raw GitHub first, jsDelivr second.
        // This stays the fallback for any page the archive cannot serve.
        val svgFile = store.pageFile(page, MushafPageFormat.SVG)
        for (url in listOf(source.svgPageFallbackUrl(page), source.svgPageUrl(page))) {
            if (downloadToFile(url, svgFile) && cache.isValidSvg(svgFile)) {
                return FetchResult(page, MushafPageFormat.SVG, svgFile, fromCache = false)
            }
            svgFile.delete()
        }
        return FetchResult(page, null, null, fromCache = false)
    }

    /**
     * Downloads [from]..[to], skipping pages already valid, retrying failures
     * up to [attempts] times with a short back-off. [shouldContinue] lets the
     * caller stop between pages (e.g. Wi-Fi lost). [onProgress] fires per page.
     */
    fun downloadRange(
        from: Int,
        to: Int,
        attempts: Int = 2,
        shouldContinue: ((page: Int) -> Boolean)? = null,
        onProgress: ((Progress) -> Unit)? = null
    ): RunResult {
        val lo = from.coerceIn(1, MushafConfig.TOTAL_PAGES)
        val hi = to.coerceIn(lo, MushafConfig.TOTAL_PAGES)
        val total = hi - lo + 1
        if (shouldContinue?.invoke(lo) == false) return RunResult(0, total, 0, 0, emptyList())
        val probe = source.probePng()
        var done = 0
        var failed = 0
        var skipped = 0
        val failedPages = mutableListOf<Int>()
        for (page in lo..hi) {
            if (shouldContinue != null && !shouldContinue(page)) break
            if (cache.isPageCached(page)) {
                skipped++
                done++
                onProgress?.invoke(Progress(done, total, page, failed, skipped))
                continue
            }
            var stored = false
            for (attempt in 1..attempts.coerceIn(1, 3)) {
                if (shouldContinue?.invoke(page) == false) break
                if (fetchPage(page, probe).file != null) {
                    stored = true
                    break
                }
                if (attempt < attempts) Thread.sleep(400L * attempt)
            }
            if (!stored) {
                failed++
                failedPages += page
            }
            done++
            onProgress?.invoke(Progress(done, total, page, failed, skipped))
        }
        return RunResult(done, total, failed, skipped, failedPages)
    }

    /**
     * Repair sweep: re-downloads only the pages in [from]..[to] that are
     * missing or corrupt. This is the MissingPageDownloadWorker /
     * PartialPageCheckingWorker role from the reference app, and the entry
     * point for a periodic maintenance worker (see class doc).
     */
    fun repairMissing(
        from: Int = 1,
        to: Int = MushafConfig.TOTAL_PAGES,
        onProgress: ((Progress) -> Unit)? = null
    ): RunResult {
        val missing = cache.missingPages(from, to)
        if (missing.isEmpty()) {
            return RunResult(0, 0, 0, to - from + 1, emptyList())
        }
        val probe = source.probePng()
        var failed = 0
        val failedPages = mutableListOf<Int>()
        var done = 0
        for (page in missing) {
            if (fetchPage(page, probe).file == null) {
                failed++
                failedPages += page
            }
            done++
            onProgress?.invoke(Progress(done, missing.size, page, failed, 0))
        }
        return RunResult(done, missing.size, failed, 0, failedPages)
    }

    /**
     * Whole-edition ZIP path — DISABLED until a ZIP URL verifies live.
     * Today [MushafConfig.pngEditionZipUrl] 404s on every width, so this
     * returns [ZipResult.Unverified] without a network call when the probe
     * fails, and is only wired to run when a future probe proves a ZIP
     * (content-type application/zip + PK magic + a central directory that
     * lists 604 page entries). Kept as the one-line switch for that day:
     * implement the unzip + per-page validation here, and the per-page
     * [fetchPage] path above automatically becomes the repair worker.
     *
     * NOTE (Instinct archive, 2026-12-09): this function is about the
     * files.quran.app per-edition ZIPs — it is NOT the byte-range pages
     * archive. Instinct's archive (79,693,437 bytes, Range GET, expect
     * 206) is a different file whose URL is still needed from Instinct;
     * when it arrives it gets its own fetch path in [fetchPage] (see the
     * class doc), not a ZIP download here — a byte-range archive is read
     * page by page, never downloaded whole.
     */
    fun downloadEditionZip(width: Int): ZipResult {
        val url = MushafConfig.pngEditionZipUrl(width)
        val head = http.head(url)
        val isZip = head.status in 200..299 &&
            (head.contentType?.lowercase()?.contains("zip") == true)
        if (!isZip) return ZipResult.Unverified(url, head.status)
        // A verified ZIP still needs: range-GET the first bytes for PK magic,
        // stream-download to a temp file, unzip, validate every page with
        // MushafCache.isValidPng, and only then move pages into the store.
        // Not implemented until a URL verifies — a half-built ZIP path that
        // can never run would be dead code pretending to be a feature.
        return ZipResult.NotImplemented(url)
    }

    private fun downloadToFile(url: String, target: File): Boolean {
        // The temp file is named outside the try so the failure path can remove it (build review, 25 Dec): a
        // copyTo that broke - connection dropped mid-page - left "${target.name}.tmp" on disk for good.
        val tmp = File(target.parentFile, "${target.name}.tmp")
        return try {
            val res = http.get(url, timeoutMs = 30_000)
            val stream = res.stream ?: return false
            target.parentFile?.mkdirs()
            stream.use { input ->
                FileOutputStream(tmp).use { out -> input.copyTo(out) }
            }
            if (!tmp.renameTo(target)) {
                tmp.delete()
                return false
            }
            true
        } catch (_: Exception) {
            tmp.delete()
            false
        }
    }

    data class FetchResult(
        val page: Int,
        val format: MushafPageFormat?,
        val file: File?,
        val fromCache: Boolean
    )

    sealed interface ZipResult {
        /** The ZIP URL did not verify (status code recorded for the report). */
        data class Unverified(val url: String, val status: Int) : ZipResult

        /** The URL verified but the unzip path is not built yet. */
        data class NotImplemented(val url: String) : ZipResult

        /** Whole edition downloaded, unzipped and validated. */
        data class Done(val url: String, val pagesStored: Int) : ZipResult
    }
}
