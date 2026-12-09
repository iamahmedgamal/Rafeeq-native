package eg.rafeeq.app.mushaf

import java.io.File

/**
 * Where a Mushaf page comes from, and the one-per-process probe that decides
 * whether the PNG path may be used at all.
 *
 * Port of the PNG half of ~/workspace/rafeeq-phase1/src/utils/mushafCache.js
 * (mushafPngPageCandidates, probeMushafPng, mushafPngPageUrl,
 * isRealPngResponse, mushafPngWidth) with one deliberate change: Phase 1
 * probed inside the browser; here the probe is explicit, runs once per
 * process, and its result is a value ([PngProbeResult]) the reader can show
 * ("صور مطبوعة غير متاحة حالياً" vs silently falling back).
 *
 * LIVE STATE (probed 2026-12-09): the probe FAILS today — every candidate
 * returns 404, or 200 with an HTML page. So the reader always takes the
 * SVG path. That is the correct behaviour, not a bug: a guessed URL must
 * never be presented as the printed page.
 */
class MushafPageSource(
    private val http: MushafHttp,
    private val store: MushafFileStore,
    private val screenWidthPx: Int
) {
    /** Result of the one-per-process PNG probe. */
    sealed interface PngProbeResult {
        /** A candidate returned real PNG bytes; [template] builds page URLs. */
        data class Verified(val template: String) : PngProbeResult

        /** No candidate returned real PNG bytes. [attempted] lists what was tried. */
        data class Unverified(val attempted: List<String>) : PngProbeResult

        /** The probe has not run yet in this process. */
        data object NotProbed : PngProbeResult
    }

    @Volatile
    private var probeResult: PngProbeResult = PngProbeResult.NotProbed

    val pngWidth: Int = MushafConfig.pngWidthForScreenWidthPx(screenWidthPx)

    /**
     * Probes the PNG candidates for page 1 (small range request, 8 bytes
     * enough for the magic check). Runs at most once per process; later
     * calls return the cached result. A candidate counts only when the
     * response is 2xx AND content-type is image/png AND the first 8 bytes
     * are the PNG magic — a 200-with-HTML catch-all (android.quran.com)
     * fails here on purpose.
     */
    fun probePng(): PngProbeResult {
        val current = probeResult
        if (current !is PngProbeResult.NotProbed) return current
        val attempted = MushafConfig.pngPageCandidates(1, pngWidth)
        for (candidate in attempted) {
            try {
                val res = http.get(candidate, rangeStart = 0, rangeEnd = 15, timeoutMs = 5_000)
                val stream = res.stream ?: continue
                val head = ByteArray(16)
                var read = 0
                try {
                    while (read < 8) {
                        val n = stream.read(head, read, 8 - read)
                        if (n < 0) break
                        read += n
                    }
                } finally {
                    try { stream.close() } catch (_: Exception) { }
                }
                if (res.status in 200..299 &&
                    MushafHttpClient.isPngContentType(res.contentType) &&
                    MushafHttpClient.isPngMagic(head)
                ) {
                    val template = candidate.replace("/001.png", "/{page}.png")
                    probeResult = PngProbeResult.Verified(template)
                    return probeResult
                }
            } catch (_: Exception) {
                // One dead candidate must not kill the probe; try the next.
            }
        }
        probeResult = PngProbeResult.Unverified(attempted)
        return probeResult
    }

    /** Builds the PNG URL for [page] from a verified template, or null. */
    fun pngPageUrl(page: Int, probe: PngProbeResult): String? {
        val template = (probe as? PngProbeResult.Verified)?.template ?: return null
        return template
            .replace("{page}", MushafConfig.pad3(page))
            .replace("{width}", pngWidth.toString())
    }

    /** The live SVG URL for [page] (primary CDN). Verified 2026-12-09. */
    fun svgPageUrl(page: Int): String = MushafConfig.svgPageUrl(page)

    /** The live SVG URL for [page] (raw GitHub fallback). Verified 2026-12-09. */
    fun svgPageFallbackUrl(page: Int): String = MushafConfig.svgPageFallbackUrl(page)

    /**
     * Resolves the local file a page should be read from / written to.
     * PNG wins only when the probe verified it; otherwise SVG. A page is
     * never stored under the wrong extension: a PNG file and an SVG file for
     * the same page are different cache entries, and [MushafCache] validates
     * each by its own magic before serving it.
     */
    fun localFile(page: Int, probe: PngProbeResult): File =
        if (probe is PngProbeResult.Verified) {
            store.pageFile(page, MushafPageFormat.PNG)
        } else {
            store.pageFile(page, MushafPageFormat.SVG)
        }
}
