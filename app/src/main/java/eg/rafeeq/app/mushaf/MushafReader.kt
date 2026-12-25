package eg.rafeeq.app.mushaf

import java.io.File

/**
 * Reader state machine: page loading, prefetch, ayah hit-testing (when
 * the ayahinfo DB exists), highlight following, and the play/stop toggle.
 * It owns no Android UI and no sound: it drives
 * [MushafDownloader], [MushafAyahinfo], [MushafSettings] and
 * [MushafPlaybackController], and reports state the Compose screen mirrors.
 * Gesture MEANING (select / seek / toggle chrome) lives in the Compose
 * screen ([MushafReaderScreen]) — the reader only finds ayahs and plays
 * them.
 *
 * Ported behaviour (file:line refs in MUSHAF_PLAN.md §7):
 *  - Page load + warm next page: Worship.jsx ~L430-460 (fetchAndCacheMushafPage
 *    for the page, then prefetch page+1 so swiping feels instant).
 *  - Gestures follow the Quran reference app (Quran-3650 v3.6.5,
 *    AyahTrackerPresenter.handleTouchEvent): long-press SELECTS an ayah
 *    (or extends the selection to a range), tap moves the selection /
 *    seeks while playing / toggles the chrome, double-tap clears the
 *    selection — the mapping lives in [MushafReaderScreen]; this class
 *    only hit-tests ([tapImageAt]) and plays ([playAyahAt]).
 *    [LONG_PRESS_MS] (460 ms) is retained from Phase 1 for parity/tests;
 *    the screen uses detectTapGestures' own long-press timeout.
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
        val isPlaying: Boolean,
        /**
         * Bumped when the recitation could not continue into the next page by itself (Claude's review, item 11). The
         * screen watches it and says so once; the manual presses report their own failure at the press instead.
         */
        val playFailureToken: Int = 0,
        /**
         * True when this page's ayah text could not be obtained (main, 25 Dec): the coordinate DB is on the device
         * and a press can find the verse's place, but the hit cannot be turned into a verse. The press says so
         * instead of swallowing it.
         */
        val metaFailed: Boolean = false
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
    /** Set by the load thread once the page's text was tried and did not arrive; cleared on every page turn. */
    private var metaFetchFailed: Boolean = false
    private var activeAyahIndex: Int = 0
    private var playFailureToken: Int = 0
    // An observer (including the very first Compose subscriber) must never open
    // SQLite or walk 604 files. The actual reader/pack workers refresh these.
    @Volatile private var diskHighlightsAvailable: Boolean = false
    @Volatile private var diskCachedCount: Int = 0
    // Serialize disk-count scans on IO workers, never on the UI thread.
    private val diskCountLock = Any()
    // Copy-on-write, not a plain set (Claude's review, item 12): a listener is added and removed on the main thread
    // while the page-loading thread emits through the same set, and a mutableSetOf read during a write throws
    // ConcurrentModificationException - a crash on the reader's busiest path. Copy-on-write makes the emit side read
    // a stable snapshot, and adds/removes are rare enough that the copy costs nothing worth measuring.
    private val listeners = java.util.concurrent.CopyOnWriteArraySet<Listener>()

    // Monotonic load generation: openPage runs on a worker thread, and a
    // slow load for page N must never land after the user already turned
    // to page N+1 — that painted the old page's file/meta (and marked it
    // read) under the new page number, so the texts on screen belonged
    // to two different pages at once. Only the latest generation writes.
    @Volatile private var loadGeneration: Int = 0

    // DIAG (temporary, with the offline-open fix): counts that make one line answer why the stored-page count
    // did not publish. No behaviour depends on them.
    private val snapshotCount = java.util.concurrent.atomic.AtomicInteger()
    private val emitCount = java.util.concurrent.atomic.AtomicInteger()
    private val countComputes = java.util.concurrent.atomic.AtomicInteger()
    private val countErrors = java.util.concurrent.atomic.AtomicInteger()
    @Volatile private var lastCountError: String = "none"

    /** DIAG: printed by the test thread when the count does not arrive, so it is never the stuck worker printing. */
    internal fun countDiagnostics(): String =
        "generation=$loadGeneration field=$diskCachedCount snapshotCount=${snapshotCount.get()} " +
            "emits=${emitCount.get()} listeners=${listeners.size} computes=${countComputes.get()} " +
            "countErrors=${countErrors.get()} lastCountError=$lastCountError"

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
            // The ayah being heard is the last-read position too — saved
            // locally, so reopening offline resumes at this ayah.
            if (track != null) {
                val name = meta?.ayahs?.firstOrNull {
                    it.sura == track.sura && it.numberInSurah == track.ayah
                }?.surahNameAr ?: ""
                settings.markRead(track.page, track.sura, name, track.ayah)
            }
            emit()
        }
    }

    init {
        playback.addListener(playbackListener)
        // dec10 autoAdvancePage (Worship.jsx): when the last ayah of a page
        // ends while the reader is playing page-by-page, the reader turns to
        // the next page and starts its first ayah. This is a continuation of
        // playback the user started, not a fresh start — and it only fires
        // while the play session that exhausted is still current, so a stop
        // pressed while the next page loads silences it.
        playback.onQueueExhausted = { last ->
            val m = meta
            val lastAyah = m?.ayahs?.lastOrNull()
            if (last != null && lastAyah != null && page < MushafConfig.TOTAL_PAGES &&
                last.page == page && last.sura == lastAyah.sura && last.ayah == lastAyah.numberInSurah
            ) {
                openPage(page + 1, autoplay = true, autoplaySession = playback.session)
            }
        }
    }

    fun addListener(l: Listener) {
        listeners += l
        l.onReaderChanged(safeSnapshot())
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
        // A snapshot is a memory-only read, including on registration,
        // playback callbacks and touch handlers. Catching IOException alone
        // cannot prevent synchronous disk I/O from blocking the first frame.
        highlightsAvailable = diskHighlightsAvailable,
        cachedCount = diskCachedCount,
        isPlaying = playback.isPlaying,
        playFailureToken = playFailureToken,
        metaFailed = metaFetchFailed
    )

    // The initial subscriber and subsequent emissions use the same fallback.
    private fun safeSnapshot(): ReaderState = runCatching {
        snapshotCount.incrementAndGet()
        snapshot()
    }.getOrElse {
        logW("snapshot failed on page $page: ${it.javaClass.simpleName}", it)
        ReaderState(
            page = page, pageState = pageState, pageFile = pageFile, format = format, meta = null,
            activeAyahIndex = activeAyahIndex, highlightsAvailable = diskHighlightsAvailable, cachedCount = diskCachedCount,
            isPlaying = false, playFailureToken = playFailureToken, metaFailed = metaFetchFailed,
        )
    }

    private fun emit() {
        emitCount.incrementAndGet()
        val s = safeSnapshot()
        listeners.forEach { try { it.onReaderChanged(s) } catch (_: Exception) { } }
    }

    /** Called only by the page/host IO workers, after READY has been emitted. */
    private fun refreshHighlightsAvailability(generation: Int) {
        if (generation != loadGeneration) return
        val available = runCatching { ayahinfo.isAvailable() }.getOrDefault(false)
        if (generation == loadGeneration && diskHighlightsAvailable != available) {
            diskHighlightsAvailable = available
            emit()
        }
    }

    /**
     * How many page files are on disk. This is a fact about the store, not about the page being opened (main,
     * 25 Dec, from the review): it is not gated on [loadGeneration] - turning a page does not make a stored count
     * wrong - and the worker calls it before the optional DB check and before the page's metadata fetch, so a slow
     * or failing DB, or a metadata fetch that throws, can never leave the count at zero. Published only when it
     * changes, never per emission.
     */
    private fun refreshCachedCount(): Int? {
        var changed = false
        val count = synchronized(diskCountLock) {
            countComputes.incrementAndGet()
            val value = try {
                cache.countCachedPages()
            } catch (e: Exception) {
                countErrors.incrementAndGet()
                lastCountError = e.javaClass.simpleName + ": " + e.message
                logW("cached page count failed: " + e.javaClass.simpleName, e)
                // Unknown is not zero. Keep the last known count intact.
                return null
            }
            if (diskCachedCount != value) {
                diskCachedCount = value
                changed = true
            }
            value
        }
        // Publish after releasing the scan lock. No page generation check:
        // this is the total cache property, not the loaded page's metadata.
        if (changed) emit()
        return count
    }

    /**
     * A log line must never end a page load. android.util.Log is a stub in unit tests and throws there
     * ("not mocked"), which killed this worker before the stored-page count could publish.
     */
    private fun logW(message: String, throwable: Throwable? = null) {
        runCatching { android.util.Log.w("MushafReader", message, throwable) }
    }

    /** Warm the next page so a swipe paints from disk instead of waiting for a decode (Phase 1 L454). */
    private fun warmNextPage(p: Int, probe: MushafPageSource.PngProbeResult) {
        if (p >= MushafConfig.TOTAL_PAGES) return
        Thread({
            try {
                // An already cached next page needs NO network probe either.
                if (cache.cachedPage(p + 1) == null) {
                    val warmProbe = if (probe is MushafPageSource.PngProbeResult.NotProbed) {
                        source.probePng()
                    } else {
                        probe
                    }
                    downloader.fetchPage(p + 1, warmProbe)
                }
            } catch (_: Exception) {
            }
        }, "MushafWarm-$p").start()
    }

    /** IO-only: refresh optional data without changing the page or saved reading position. */
    fun refreshOptionalState(retryMeta: Boolean = false) {
        val generation = loadGeneration
        val currentPage = page
        refreshCachedCount() // independent of optional DB/meta; IO worker only
        refreshHighlightsAvailability(generation)
        if (retryMeta && metaFetchFailed) {
            val fetched = runCatching { fetchPageMeta(currentPage) }.getOrNull()
            if (generation != loadGeneration) return
            if (fetched != null) {
                meta = fetched
                metaFetchFailed = false
            }
        }
        if (generation == loadGeneration) emit()
    }

    /**
     * Opens [newPage]. Loads the page file (cache first, network if needed),
     * fetches the page's ayah list, records the read position, and warms
     * the next page in the background. [autoplay] exists only for the
     * internal "continue to the next page while playing" step — the UI
     * never passes true on open, and playback across a page turn is
     * continued by the queue, not by re-triggering play here. [autoplaySession]
     * is the play session that asked for the advance; the first ayah only
     * starts while that session is still current (a stop in between wins).
     */
    fun openPage(newPage: Int, autoplay: Boolean = false, autoplaySession: Long = -1) {
        val p = newPage.coerceIn(1, MushafConfig.TOTAL_PAGES)
        // Leaving a page the user was reading records it (main, 25 Dec). Not the page being opened: that one is
        // only where they stopped once it is shown and they leave it or close the reader.
        if (p != page) recordResume(page)
        // Leaving a page stops nothing by itself; the service keeps playing
        // only when the queue says so. But a plain page turn while the
        // reader is NOT playing must never start sound — autoplay is false
        // on every UI path, by construction.
        page = p
        val generation = ++loadGeneration
        pageState = PageState.LOADING
        pageFile = null
        format = null
        // The previous page's ayahs must not sit under the new page number
        // while it loads (the early emit below would paint them there).
        meta = null
        metaFetchFailed = false
        activeAyahIndex = 0
        emit()
        // The load below does blocking network I/O (PNG probe, page
        // download, page-meta fetch), and the Compose screen calls this
        // from click handlers on the main thread — so it runs on a worker
        // thread and reports back through emit(), the same raw-Thread
        // style as the prefetch below. Never call this on the main thread
        // expecting the page to be loaded when it returns.
        Thread {
            // A cached page needs no network probe: probing first put up to
            // seconds of «جارٍ تحميل الصفحة…» in front of a page already on
            // disk. The probe only matters for a page that must be fetched.
            val (probe, result) = try {
                val pageProbe = if (cache.cachedPage(p) != null) {
                    MushafPageSource.PngProbeResult.NotProbed
                } else {
                    source.probePng()
                }
                pageProbe to downloader.fetchPage(p, pageProbe)
            } catch (e: Exception) {
                logW("page $p load failed", e)
                if (generation == loadGeneration) {
                    pageFile = null
                    format = null
                    pageState = PageState.ERROR
                    emit()
                }
                return@Thread
            }
            if (generation != loadGeneration) return@Thread
            if (result.file != null) {
                pageFile = result.file
                format = result.format
                pageState = PageState.READY
            } else {
                // This branch runs on the page worker. A failed scan must still
                // emit a recoverable state and never block the UI thread.
                val count = refreshCachedCount()
                if (generation != loadGeneration) return@Thread
                // Only a successful scan proving zero means there are no pages.
                pageState = if (count == 0) PageState.OFFLINE_EMPTY else PageState.ERROR
            }
            // Paint the page NOW, before any optional store work (main, 25 Dec). The ayah meta below is a separate
            // network fetch; waiting for it kept the loading line on screen long after the page file itself was
            // ready (Ahmed's video). The same rule now covers the position write: a page that decoded is drawn
            // first, and a store that throws can no longer stop the state from arriving.
            emit()
            // Count and warm BEFORE anything optional (main, 25 Dec, from the review): the stored-page count is a
            // fact about the store and the next page is a disk read, so neither may sit behind a DB check that can
            // block or a metadata fetch that can throw. With them last, a partial pack showed 0 pages and the
            // reader said «تعذّر تحميل الصفحة» instead of «المصحف ناقص».
            if (result.file != null) refreshCachedCount() // failure branch already scanned once
            if (generation != loadGeneration) return@Thread
            warmNextPage(p, probe)
            // A real cached page is READY before optional DB verification.
            // No network probe or directory scan is needed to paint it.
            refreshHighlightsAvailability(generation)
            if (generation != loadGeneration) return@Thread
            if (result.file != null) {
                // A page that loaded is not by itself where the user stopped (main, 25 Dec): writing the resume on
                // every load made any open - a browse from page 1, a jump through the index - the new resume point.
                // The resume belongs to the page the reader LEAVES, so a load only seeds it when there is none yet
                // (first ever open, fresh install). Turning and closing write it; see recordResume().
                runCatching {
                    if (settings.readResume() == null) {
                        settings.markRead(p, MushafConfig.surahForPage(p), "")
                    }
                }.onFailure {
                    logW(
                        "page $p: could not record the read position (${it.javaClass.simpleName}) - the page is still readable",
                        it,
                    )
                }
            }
            // Two attempts, each failure logged with its reason (main, 25 Dec): one failed read used to leave the
            // page with no ayah text for as long as it stayed open, and every long press on it answered with
            // nothing and no line anywhere saying why.
            var fetchedMeta: MushafAyahinfo.PageMeta? = null
            for (attempt in 1..2) {
                fetchedMeta = try {
                    fetchPageMeta(p)
                } catch (e: Exception) {
                    logW("page $p meta attempt $attempt threw ${e.javaClass.simpleName}", e)
                    null
                }
                if (fetchedMeta != null) break
            }
            if (generation != loadGeneration) return@Thread
            meta = fetchedMeta
            metaFetchFailed = fetchedMeta == null
            if (fetchedMeta == null) {
                logW("page $p: no ayah text after 2 attempts - a press can find the verse but cannot name it")
            }
            // Only a page that actually loaded may be recorded as read (build review, 25 Dec): this block runs
            // after the failure branch too, so a page whose file never arrived still saved itself as the last
            // read whenever its ayah meta came back - the opposite of what the comment above promises.
            runCatching { meta?.takeIf { pageState == PageState.READY }?.let {
                // Restore the saved ayah on this page (offline reopen
                // included: the position came from the local store, only
                // the ayah list needed the network). Then re-save with
                // the real surah name, keeping that ayah.
                val saved = settings.readResume()
                val savedAyah = if (saved != null && saved.page == p) saved.ayah else 0
                if (savedAyah > 0) {
                    val idx = it.ayahs.indexOfFirst { a ->
                        a.sura == saved?.surahNum && a.numberInSurah == savedAyah
                    }
                    if (idx >= 0) activeAyahIndex = idx
                }
                val savedAyahEntry = it.ayahs.getOrNull(activeAyahIndex)
                    ?.takeIf { a -> savedAyah > 0 && a.numberInSurah == savedAyah }
                // Same rule as above: the ayah list arriving is not the user stopping here. It seeds a resume only
                // when the store has none; otherwise the position is written when the page is left.
                if (settings.readResume() == null) {
                    settings.markRead(
                        p,
                        savedAyahEntry?.sura ?: it.firstSurah,
                        savedAyahEntry?.surahNameAr ?: it.firstSurahNameAr,
                        savedAyah
                    )
                }
            } }.onFailure {
                logW("page $p: could not update read metadata", it)
            }
            emit()
            if (autoplay) {
                // Only reachable from the playing-queue path: start the new
                // page's first ayah because the queue ran out, not because the
                // user opened a page. Kept explicit so a future reader cannot
                // turn "open page" into "start audio" by accident — and only
                // while the session that asked for the advance is still
                // current: a stop pressed while this page was loading wins.
                if (autoplaySession < 0 || playback.session == autoplaySession) {
                    // A page with no audio for the chosen reciter used to end the recitation in silence with the
                    // button still reading «إيقاف» (Claude's review, item 11). The screen says it once.
                    if (!playAyahAt(0)) {
                        playFailureToken++
                        emit()
                    }
                }
            }
        }.start()
    }

    /**
     * The page file already on disk, or null. The reader screen uses it to pre-decode the two pages
     * a finger can reach, so a swipe paints in the frame it lands instead of waiting for a decode
     * (Ahmed, 21 Dec: «السحب … فيه تعليق»). Read-only and cheap: [MushafCache.cachedPage] validates
     * the file's header, nothing is downloaded.
     */
    fun cachedPageFile(page: Int): File? = cache.cachedPage(page)?.file

    fun nextPage() {
        if (page < MushafConfig.TOTAL_PAGES) openPage(page + 1)
    }

    fun previousPage() {
        if (page > 1) openPage(page - 1)
    }

    /**
     * Start recitation from that ayah. Called from the selection actions
     * row («استمع من هنا»), the tafsir sheet («استمع للآية»), the control
     * strip, and the tap-to-seek path while playing. This is the ONLY entry
     * point that starts sound from the reader.
     *
     * Returns whether sound actually started (Claude's review, item 3): it used to return nothing, so a page
     * whose meta never loaded, an index outside the page, or a reciter with no ayah files were all a silent
     * press on a live button. The caller turns a false into a sentence; nothing else about the path changes.
     */
    fun playAyahAt(index: Int): Boolean {
        val ayahs = meta?.ayahs ?: return false
        if (index !in ayahs.indices) return false
        activeAyahIndex = index
        val ayah = ayahs[index]
        settings.markRead(page, ayah.sura, ayah.surahNameAr, ayah.numberInSurah)
        val started = playback.playFromAyah(
            // Read fresh from the store on every play: the reciter select
            // lives in the Mushaf section and may have changed after this
            // reader was built (2026-12-15 — it previously never reached
            // the reader at all).
            reciterId = settings.reciterId,
            page = page,
            pageAyahs = ayahs,
            startIndex = index
        )
        emit()
        return started
    }

    /**
     * Hit-test the page image at image-pixel coordinates ([xPx], [yPx]).
     * Works only when the ayahinfo DB is available; without it the
     * hit-test returns null (the ayah list + explicit play button are the
     * path). Returns the ayah that was hit, or null. This only FINDS the
     * ayah — the screen decides what a hit means (move the selection,
     * seek while playing, nothing).
     */
    /**
     * Make that ayah the active one, without starting sound (Claude's review, item 9). Long-pressing a row in the ayah
     * list selected it but left the active ayah where it was, so the play and tafsir buttons - and the wash on the row -
     * still pointed at the previous verse. The tap hit-test has always moved it; the list did not.
     */
    fun selectAyah(index: Int) {
        val ayahs = meta?.ayahs ?: return
        if (index !in ayahs.indices) return
        activeAyahIndex = index
        emit()
    }

    fun tapImageAt(xPx: Float, yPx: Float, expectedPage: Int = page): MushafAyahinfo.AyahHit? {
        if (page != expectedPage || !ayahinfo.isAvailable()) return null
        val hit = ayahinfo.hitTest(expectedPage, xPx, yPx) ?: return null
        if (page != expectedPage) return null
        val idx = meta?.ayahs?.indexOfFirst {
            it.sura == hit.sura && it.numberInSurah == hit.ayah
        } ?: -1
        if (idx >= 0) {
            activeAyahIndex = idx
            val ayah = meta?.ayahs?.getOrNull(idx)
            if (ayah != null) {
                // A storage failure must not swallow a successful verse selection.
                runCatching { settings.markRead(expectedPage, ayah.sura, ayah.surahNameAr, ayah.numberInSurah) }
                    .onFailure { logW("could not save selected ayah", it) }
            }
        }
        emit()
        return hit
    }

    /** "Play from the start of this page" — the explicit image-view button. */
    fun playFromPageStart(): Boolean = playAyahAt(0)

    /**
     * The reader's single play/stop toggle (same button, same call).
     *
     * Ahmed, 23 Dec on build 479: «لما بفتح المصحف، وأنا فاتح الصورة، بدوس على استماع — بدون استلام ما بيشغّلش
     * حاجة». He was right, and the cause was one line: [MushafPlaybackController.toggle] answers IDLE with `false`
     * and does nothing ("the UI starts via playFromAyah"), and this was the only call the «استماع» button made. So
     * with nothing already playing — which is every fresh open — the press went nowhere: no sound, no spinner, no
     * message. The toggle now starts the page when there is nothing to toggle, which is what the button says it
     * does. Stopping, pausing and resuming are unchanged.
     */
    /** True when the action was handled; a successful stop is not a start failure. */
    fun togglePlayback(): Boolean {
        if (playback.state == MushafPlaybackController.State.IDLE) {
            // playAyahAt reports immediate failure (missing ayah data/audio, etc.).
            return playAyahAt(activeAyahIndex.coerceAtLeast(0))
        }
        playback.toggle()
        emit()
        return true
    }

    fun stopPlayback() {
        playback.stop()
        emit()
    }

    /**
     * The reader is closing: the page on screen is where the user stopped (main, 25 Dec). Called from the host's
     * dispose; a page that never loaded is not recorded.
     */
    fun recordResumeOnClose() = recordResume(page)

    /**
     * Writes the resume for a page the user actually leaves, keeping the surah it already carried. The ayah the
     * user was on is written by playback and by playAyahAt, so a page turn keeps a page-level position and does
     * not carry another page's ayah.
     */
    private fun recordResume(p: Int) {
        if (p <= 0 || p != page || pageState != PageState.READY) return
        runCatching {
            val previous = settings.readResume()
            val surah = if (previous != null && previous.page == p && previous.surahNum > 0) {
                previous.surahNum
            } else {
                MushafConfig.surahForPage(p)
            }
            settings.markRead(p, surah, "")
        }.onFailure {
            logW(
                "page $p: could not record the read position (${it.javaClass.simpleName}) - the page is still readable",
                it,
            )
        }
    }

    /**
     * The reciter currently selected in the Mushaf section, backed by
     * [MushafSettings.reciterId] (the select's own key) so reads are
     * always current and writes persist where the select reads them.
     */
    var currentReciterId: String
        get() = settings.reciterId
        set(value) {
            settings.reciterId = value
        }

    /** Highlights of the requested page; callers bind the result to that same page. */
    fun highlightsForPage(expectedPage: Int = page): List<MushafAyahinfo.AyahHighlight> =
        if (ayahinfo.isAvailable()) ayahinfo.highlightsForPage(expectedPage) else emptyList()
}
