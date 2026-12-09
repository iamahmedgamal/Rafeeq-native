package eg.rafeeq.app.mushaf

import java.io.File

/**
 * Reader state machine: page loading, prefetch, long-press-ayah,
 * tap-ayah (when the ayahinfo DB exists), highlight following, and the
 * play/stop toggle. It owns no Android UI and no sound: it drives
 * [MushafDownloader], [MushafAyahinfo], [MushafSettings] and
 * [MushafPlaybackController], and reports state the Compose screen mirrors.
 *
 * Ported behaviour (file:line refs in MUSHAF_PLAN.md §7):
 *  - Page load + warm next page: Worship.jsx ~L430-460 (fetchAndCacheMushafPage
 *    for the page, then prefetch page+1 so swiping feels instant).
 *  - Long-press ayah → play from that ayah, 460 ms: Worship.jsx L1282-1290
 *    (startLongPressAyah) + L1416-1421 (touch/mouse handlers). In Compose
 *    this is detectTapGestures(onLongPress=…) — same 460 ms threshold is
 *    kept as [LONG_PRESS_MS] so the feel matches.
 *  - "Play from the start of this page" button + single play/stop toggle:
 *    Worship.jsx L1548-1558 (explicit button; the image has no per-ayah tap
 *    zones without the ayahinfo DB) and L1559-1560 (one toggle button).
 *  - No-autoplay: opening the reader never calls playback. Ever.
 *  - Resume: the reader opens at [MushafSettings.resumePage] when it is
 *    non-zero, else [MushafSettings.lastPageFallback].
 */
class MushafReader(
    private val downloader: MushafDownloader,
    private val source: MushafPageSource,
    private val cache: MushafCache,
    private val settings: MushafSettings,
    private val ayahinfo: MushafAyahinfo.AyahinfoStore,
    private val playback: MushafPlaybackController,
    private val fetchPageMeta: (page: Int) -> MushafAyahinfo.PageMeta?
) {
    companion object {
        /** Long-press threshold in ms — matches Phase 1 (460 ms). */
        const val LONG_PRESS_MS: Long = 460L
    }

    enum class PageState { LOADING, READY, OFFLINE_EMPTY, ERROR }

    data class ReaderState(
        val page: Int,
        val pageState: PageState,
        val pageFile: File?,
        val format: MushafPageFormat?,
        val meta: MushafAyahinfo.PageMeta?,
        val activeAyahIndex: Int,
        val highlightsAvailable: Boolean,
        val cachedCount: Int,
        val isPlaying: Boolean
    )

    interface Listener {
        fun onReaderChanged(state: ReaderState)
    }

    var page: Int = settings.resumePage().takeIf { it != 0 }
        ?: settings.lastPageFallback()
        private set

    private var pageState: PageState = PageState.LOADING
    private var pageFile: File? = null
    private var format: MushafPageFormat? = null
    private var meta: MushafAyahinfo.PageMeta? = null
    private var activeAyahIndex: Int = 0
    private val listeners = mutableSetOf<Listener>()

    private val playbackListener = object : MushafPlaybackController.Listener {
        override fun onPlaybackChanged(
            state: MushafPlaybackController.State,
            track: MushafPlaybackController.Track?
        ) {
            // Follow the recitation: when the engine moves to an ayah on
            // another page, the reader moves with it (Phase 1 onTrack).
            if (track != null && track.page != page) {
                openPage(track.page, autoplay = false)
            }
            activeAyahIndex = meta?.ayahs?.indexOfFirst {
                it.sura == track?.sura && it.numberInSurah == track?.ayah
            }?.takeIf { it >= 0 } ?: activeAyahIndex
            emit()
        }
    }

    init {
        playback.addListener(playbackListener)
    }

    fun addListener(l: Listener) {
        listeners += l
        l.onReaderChanged(snapshot())
    }

    fun removeListener(l: Listener) {
        listeners -= l
    }

    private fun snapshot(): ReaderState = ReaderState(
        page = page,
        pageState = pageState,
        pageFile = pageFile,
        format = format,
        meta = meta,
        activeAyahIndex = activeAyahIndex,
        highlightsAvailable = ayahinfo.isAvailable(),
        cachedCount = cache.countCachedPages(),
        isPlaying = playback.isPlaying
    )

    private fun emit() {
        val s = snapshot()
        listeners.forEach { try { it.onReaderChanged(s) } catch (_: Exception) { } }
    }

    /**
     * Opens [newPage]. Loads the page file (cache first, network if needed),
     * fetches the page's ayah list, records the read position, and warms
     * the next page in the background. [autoplay] exists only for the
     * internal "continue to the next page while playing" step — the UI
     * never passes true on open, and playback across a page turn is
     * continued by the queue, not by re-triggering play here.
     */
    fun openPage(newPage: Int, autoplay: Boolean = false) {
        val p = newPage.coerceIn(1, MushafConfig.TOTAL_PAGES)
        // Leaving a page stops nothing by itself; the service keeps playing
        // only when the queue says so. But a plain page turn while the
        // reader is NOT playing must never start sound — autoplay is false
        // on every UI path, by construction.
        page = p
        pageState = PageState.LOADING
        pageFile = null
        format = null
        activeAyahIndex = 0
        emit()
        // The load below does blocking network I/O (PNG probe, page
        // download, page-meta fetch), and the Compose screen calls this
        // from click handlers on the main thread — so it runs on a worker
        // thread and reports back through emit(), the same raw-Thread
        // style as the prefetch below. Never call this on the main thread
        // expecting the page to be loaded when it returns.
        Thread {
            val probe = source.probePng()
            val result = downloader.fetchPage(p, probe)
            if (result.file != null) {
                pageFile = result.file
                format = result.format
                pageState = PageState.READY
            } else {
                pageState = if (cache.countCachedPages() == 0) PageState.OFFLINE_EMPTY
                else PageState.ERROR
            }
            meta = try {
                fetchPageMeta(p)
            } catch (_: Exception) {
                null
            }
            meta?.let {
                settings.markRead(p, it.firstSurah, it.firstSurahNameAr)
            }
            emit()
            // Warm the next page so swiping feels instant (Phase 1 L454).
            if (p < MushafConfig.TOTAL_PAGES) {
                Thread {
                    try {
                        downloader.fetchPage(p + 1, probe)
                    } catch (_: Exception) {
                    }
                }.start()
            }
            if (autoplay) {
                // Only reachable from the playing-queue path: start the new
                // page's first ayah because the queue ran out, not because the
                // user opened a page. Kept explicit so a future reader cannot
                // turn "open page" into "start audio" by accident.
                playAyahAt(0)
            }
        }.start()
    }

    fun nextPage() {
        if (page < MushafConfig.TOTAL_PAGES) openPage(page + 1)
    }

    fun previousPage() {
        if (page > 1) openPage(page - 1)
    }

    /**
     * Long-press on an ayah (list row, or image tap point when the DB
     * exists): start recitation from that ayah. This is the ONLY entry
     * point that starts sound from the reader.
     */
    fun playAyahAt(index: Int) {
        val ayahs = meta?.ayahs ?: return
        if (index !in ayahs.indices) return
        activeAyahIndex = index
        playback.playFromAyah(
            reciterId = currentReciterId,
            page = page,
            pageAyahs = ayahs,
            startIndex = index
        )
        emit()
    }

    /**
     * Tap on the page image at image-pixel coordinates ([xPx], [yPx]).
     * Works only when the ayahinfo DB is available; without it the tap
     * does nothing (the ayah list + explicit play button are the path).
     * Returns the ayah that was hit, or null.
     */
    fun tapImageAt(xPx: Float, yPx: Float): MushafAyahinfo.AyahHit? {
        if (!ayahinfo.isAvailable()) return null
        val hit = ayahinfo.hitTest(page, xPx, yPx) ?: return null
        val idx = meta?.ayahs?.indexOfFirst {
            it.sura == hit.sura && it.numberInSurah == hit.ayah
        } ?: -1
        if (idx >= 0) activeAyahIndex = idx
        emit()
        return hit
    }

    /** "Play from the start of this page" — the explicit image-view button. */
    fun playFromPageStart() {
        playAyahAt(0)
    }

    /** The reader's single play/stop toggle (same button, same call). */
    fun togglePlayback() {
        playback.toggle()
        emit()
    }

    fun stopPlayback() {
        playback.stop()
        emit()
    }

    /** The reciter currently selected in the reader (persisted by the UI). */
    var currentReciterId: String = MushafReciters.default().id

    /** Highlights for the current page, for the highlight overlay. */
    fun highlightsForPage(): List<MushafAyahinfo.AyahHighlight> =
        if (ayahinfo.isAvailable()) ayahinfo.highlightsForPage(page) else emptyList()
}
