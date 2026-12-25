package eg.rafeeq.app.mushaf

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.i18n.WorshipChrome
import eg.rafeeq.app.storage.KeyValueStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import java.io.File

/**
 * Wiring for the Mushaf module: the seams the app provides, the holder that
 * builds the reader once per worship tab, and the Compose host that mounts
 * the reader screen. No DI framework — the app passes one [AppServices]
 * object down, and this file builds the module's graph from it + Context,
 * the same manual style as MainActivity.
 *
 * What lives here (and only here):
 * - [SharedPrefsMushafKeyValue]: [MushafKeyValue] over the app's
 *   [KeyValueStore] (PrefsStore), so reader settings/resume share the
 *   store every other screen uses.
 * - [MediaPlayerMushafAudioEngine]: [MushafAudioEngine] over one
 *   android.media.MediaPlayer, the same player the app's
 *   AndroidAudioEngine uses. It plays the queue in order, tries the
 *   mirror host when the primary fails, and reports each track end to
 *   the controller so the reader's highlight follows the sound. It
 *   never starts sound except from [MushafAudioEngine.play], and it
 *   has no notification of its own — lock-screen stop is a later step.
 * - [MushafModule]: the built graph (settings, reader, downloader,
 *   cache) plus [MushafModule.downloadCache], the adapter that lets
 *   the old MushafScreen download block download through the new
 *   module (verified SVG pages) instead of the dead PNG CDN.
 * - [MushafReaderHost]: mounts [MushafReaderScreen] for one page,
 *   subscribes to the reader state, and opens the page off the main
 *   thread (the reader's page load does blocking network I/O).
 */

/** [MushafKeyValue] over the app's shared store. */
class SharedPrefsMushafKeyValue(private val store: KeyValueStore) : MushafKeyValue {
    override fun get(key: String): String? = store.get(key)
    override fun set(key: String, value: String) = store.set(key, value)
    override fun remove(key: String) = store.remove(key)
}

/**
 * One MediaPlayer playing the controller's queue. Mirrors the app's
 * AndroidAudioEngine (async prepare, mirror on failure); the difference
 * is the queue: this engine owns the whole page's ayahs and advances
 * through them, calling [onTrackEnded] once per track boundary so the
 * controller's current track stays on the same ayah the ear hears.
 */
class MediaPlayerMushafAudioEngine : MushafAudioEngine {
    init {
        // One player only: the listen/adhan start stops this engine through the registry.
        eg.rafeeq.app.worship.ui.ListenPlayback.registerExternalStopper(this) { stop() }
    }

    /** Called when one track ends (or fails on every host): the controller advances. */
    var onTrackEnded: (() -> Unit)? = null

    private var player: MediaPlayer? = null
    private var queue: List<MushafPlaybackController.Track> = emptyList()
    private var paused = false
    private var ready = false
    private var index: Int = -1
    @Volatile private var released = false

    override fun play(queue: List<MushafPlaybackController.Track>, artist: String): Boolean {
        // A second play stops the first and removes its row (radio/surah).
        eg.rafeeq.app.worship.ui.ListenPlayback.stopAll()
        eg.rafeeq.app.worship.ui.ListenPlayback.stopExternal(except = this)
        stop()
        if (queue.isEmpty()) return false
        released = false
        paused = false
        this.queue = queue
        index = 0
        return playTrack(0)
    }

    private fun playTrack(i: Int): Boolean {
        if (i !in queue.indices) return false
        val track = queue[i]
        return tryUrl(track, listOf(track.url) + track.alternatives, 0)
    }

    private fun tryUrl(track: MushafPlaybackController.Track, urls: List<String>, urlIndex: Int): Boolean {
        if (released) return false
        if (urlIndex >= urls.size) {
            // Every host failed for this track: move on as if it ended.
            advancePastCurrent()
            return index in queue.indices
        }
        ready = false
        val mp = try { MediaPlayer() } catch (_: Exception) { return false }
        player = mp
        return try {
        mp.setAudioAttributes(
            AudioAttributes.Builder()
                .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .build()
        )
        mp.setOnPreparedListener {
            if (released || player !== mp) return@setOnPreparedListener
            ready = true
            if (!paused && runCatching { it.start() }.isFailure) {
                releasePlayer()
                tryUrl(track, urls, urlIndex + 1)
            }
        }
        mp.setOnCompletionListener { if (!released && player === mp) advancePastCurrent() }
        mp.setOnErrorListener { _, _, _ ->
            if (released || player !== mp) return@setOnErrorListener true
            runCatching { mp.release() }
            if (player === mp) player = null
            if (!released) tryUrl(track, urls, urlIndex + 1) else false
            true
        }
            mp.setDataSource(urls[urlIndex])
            mp.prepareAsync()
            true
        } catch (_: Exception) {
            runCatching { mp.release() }
            if (player === mp) player = null
            if (!released) tryUrl(track, urls, urlIndex + 1) else false
        }
    }

    /** The current track finished (or failed): start the next one, then tell the controller to follow. */
    private fun advancePastCurrent() {
        val next = index + 1
        releasePlayer()
        index = if (next in queue.indices) next else -1
        if (index >= 0) playTrack(index)
        onTrackEnded?.invoke()
    }

    override fun pause() {
        paused = true
        runCatching { player?.takeIf { it.isPlaying }?.pause() }
    }

    override fun resume() {
        eg.rafeeq.app.worship.ui.ListenPlayback.stopAll()
        eg.rafeeq.app.worship.ui.ListenPlayback.stopExternal(except = this)
        paused = false
        if (ready) runCatching { player?.start() }
    }

    override fun stop() {
        released = true
        releasePlayer()
        queue = emptyList()
        index = -1
    }

    override fun appendQueue(tracks: List<MushafPlaybackController.Track>) {
        if (index in queue.indices) queue = queue + tracks
    }

    private fun releasePlayer() {
        ready = false
        player?.let { mp ->
            runCatching { if (mp.isPlaying) mp.stop() }
            runCatching { mp.release() }
        }
        player = null
    }
}

/**
 * The old MushafScreen download block talks to the legacy
 * [eg.rafeeq.app.worship.ui.MushafCache] interface (cachedPages /
 * isCached / download / clear). This adapter answers it from the new
 * module: the download fetches the verified SVG page, the count is the
 * new cache's valid-page count. The old PNG CDN (cdn.islamic.network,
 * 403) is no longer consulted anywhere on this path.
 */
private class MushafModuleCacheAdapter(
    private val downloader: MushafDownloader,
    private val source: MushafPageSource,
    private val cache: MushafCache,
) : eg.rafeeq.app.worship.ui.MushafCache {
    override fun cachedPages(): Int = cache.countCachedPages()
    override fun isCached(page: Int): Boolean = cache.isPageCached(page)
    override suspend fun download(page: Int): Boolean = withContext(Dispatchers.IO) {
        runCatching { downloader.fetchPage(page, source.probePng()).file != null }.getOrDefault(false)
    }

    override fun clear() {
        cache.clear()
    }
}

/**
 * اللي محتاجاه شاشة المصحف من موديول الصوت المسموع (mp3quran v4): الكتالوج والمخزن والمشغل.
 * صغير عن قصد — الشاشة ما بتشوفش الموديول كله.
 */
class MushafAudioAccess(
    val catalog: Mp3QuranCatalog,
    val store: SurahAudioStore,
    val player: TimedSurahPlayer,
    val api: Mp3QuranV4,
    val http: MushafHttp,
)

/** The built Mushaf graph: one instance per worship tab, built once and remembered. */
class MushafModule private constructor(
    val settings: MushafSettings,
    val reader: MushafReader,
    /** Tafsir repository for the reader sheet (same http/store/page-meta as the reader). */
    val tafsir: MushafTafsirRepository,
    /** The download-block adapter for the old MushafScreen (see above). */
    val downloadCache: eg.rafeeq.app.worship.ui.MushafCache,
    /**
     * The byte-range pages archive (null when the offsets asset could not
     * be loaded — the reader then runs on SVG only). Exposed so the
     * reader host can call [ensureAyahinfoDb] (which fetches the
     * coordinate DB from it) and so a future settings action can
     * re-trigger that fetch.
     */
    val archive: MushafArchive?,
    /**
     * The file the ayahinfo coordinate DB lives in —
     * `ayahinfoFile(ARCHIVE_IMAGE_WIDTH)` (1280, the DB's native
     * width). The reader's store is built over this same file (see
     * [create]), so once [ensureAyahinfoDb] lands the bytes the store
     * becomes available with no re-wiring.
     */
    private val ayahinfoFile: File,
    /**
     * قائمة القراء من mp3quran v4 (أحمد، ٢١ ديسمبر ٢٠٢٦): بديل جدول الـ39 المكتوب بالإيد.
     * المشغل القديم [MushafPlaybackController] وجدول [MushafReciters] زي ما هما — ده إضافة.
     */
    val recitationCatalog: Mp3QuranCatalog,
    /** تلاوة سورة واحدة متصلة بتظليل من توقيتات الآيات، مع تقديم/تأخير. */
    val timedPlayer: TimedSurahPlayer,
    /** صوت السورة أوفلاين: تنزيل، حالة، مسح، وحجم. */
    val surahAudio: SurahAudioStore,
    private val recitationApi: Mp3QuranV4,
    private val http: MushafHttp,
) {
    /**
     * True once this module has attempted the ayahinfo fetch (success
     * or failure). One attempt per module lifetime: a failed fetch
     * (offline, archive unreachable) is not retried on every page
     * open — the next app launch builds a fresh module and retries.
     * The file check below still runs first, so a DB that is already
     * on disk (the common case after the first successful fetch)
     * never triggers a fetch at all.
     */
    @Volatile
    private var ayahinfoFetchAttempted = false

    /**
     * Fetches the ayahinfo coordinate DB from the pages archive into
     * [ayahinfoFile] when it is not already on disk. BLOCKING (HEAD +
     * Range GET, ~2.2 MB stored) — call only off the main thread;
     * [MushafReaderHost] opens the page first and fetches this in the background.
     * Returns null when nothing was fetched (file already on disk, no
     * archive, or an attempt already happened for this module), else
     * the archive's [MushafArchive.DbFetch]. A failure leaves the
     * reader on the ayah-list fallback — the DB upgrades precision,
     * it never gates the feature.
     */
    fun ensureAyahinfoDb(
        forceRetry: Boolean = false,
        onProgress: ((read: Long, total: Long) -> Unit)? = null
    ): MushafArchive.DbFetch? = MushafAyahinfoDownloadGate.ensure(ayahinfoFile) {
        if (ayahinfoFetchAttempted && !forceRetry) {
            android.util.Log.i("MushafWiring", "ayahinfo: an attempt already ran this session, not retrying")
            return@ensure null
        }
        val availableArchive = archive ?: run {
            android.util.Log.w("MushafWiring", "ayahinfo: no pages archive in this build (offsets asset missing or rejected)")
            return@ensure null
        }
        ayahinfoFetchAttempted = true
        availableArchive.fetchAyahinfoDb(onProgress = onProgress)
    }

    /** المدخل اللي بيتبعت لشاشة المصحف. */
    fun audio(): MushafAudioAccess = MushafAudioAccess(recitationCatalog, surahAudio, timedPlayer, recitationApi, http)

    companion object {
        fun create(context: Context, services: AppServices): MushafModule {
            val appContext = context.applicationContext
            val http = MushafHttpClient()
            val diskStore = MushafDiskStore(File(appContext.filesDir, "mushaf"))
            val keyValue = SharedPrefsMushafKeyValue(services.store)
            val settings = MushafSettings(keyValue)
            // Byte-range pages archive (wired 2026-12-10): the offsets
            // table is a bundled asset; a missing/unparseable asset (or a
            // table that fails MushafArchiveTable's checks) means no
            // archive — the reader keeps the verified SVG path, never a
            // guessed offset. The table is parsed once here, not per page.
            val archive: MushafArchive? = try {
                val json = appContext.assets.open("data/mushaf-page-offsets.json")
                    .bufferedReader(Charsets.UTF_8).use { it.readText() }
                MushafArchiveTable.parse(json)?.let { MushafArchive(http, diskStore, it) }
            } catch (_: Exception) {
                null
            }
            val source = MushafPageSource(
                http, diskStore, appContext.resources.displayMetrics.widthPixels,
                archive,
            )
            val cache = MushafCache(diskStore)
            val downloader = MushafDownloader(http, source, cache, diskStore)
            // The ayahinfo coordinate DB (`glyphs` adapter, 2026-12-10):
            // the store is built over ayahinfoFile(ARCHIVE_IMAGE_WIDTH)
            // (1280, the DB's native width — NOT the 1260 the store used
            // to be built over), and the bytes are fetched from the
            // pages archive by ensureAyahinfoDb() when the reader opens
            // (see MushafReaderHost) — NOT here: create() runs on the
            // main thread (remember{} in WorshipScreen) and the fetch is
            // network. Until the file lands, the store reports
            // unavailable and the reader uses the ayah list (AlQuran
            // Cloud) with no image tap zones; once it lands, the same
            // store (same file) becomes available with no re-wiring.
            val ayahinfo = MushafAyahinfo.SqliteAyahinfoStore(
                diskStore.ayahinfoFile(MushafConfig.ARCHIVE_IMAGE_WIDTH),
            )
            val engine = MediaPlayerMushafAudioEngine()
            val playback = MushafPlaybackController(engine)
            engine.onTrackEnded = { playback.onTrackEnded() }
            val pageStore = eg.rafeeq.app.lanes.KvWorship(services.store)
            fun pageMeta(page: Int): MushafAyahinfo.PageMeta? {
                val fetch = eg.rafeeq.app.worship.MushafPageFetch
                // The store cache first (a corrected page can be carried without a rebuild), then the bundled pack,
                // which carries all 604 pages and needs no network (main, 25 Dec). The API is the last fallback for
                // a page neither of them has, so the reader's "no text" state stays reachable.
                fetch.readCache(pageStore, page)?.let { return MushafAyahinfo.fromTextPage(it) }
                eg.rafeeq.app.worship.MushafMetaPack.page(appContext, page)?.let { return MushafAyahinfo.fromTextPage(it) }
                val fresh = MushafAyahinfo.fetchPageMeta(http, page) ?: return null
                fetch.writeCache(pageStore, page, MushafAyahinfo.toTextPage(fresh))
                return fresh
            }
            val reader = MushafReader(downloader, source, cache, settings, ayahinfo, playback) { page -> pageMeta(page) }
            val tafsir = MushafTafsirRepository(http, keyValue) { page -> pageMeta(page) }
            // التلاوة المسموعة (mp3quran v4): عميل + كتالوج بيتكاش + مخزن الصوت + المشغل المتوقّت.
            // مفيش أي شبكة هنا — كلهم كائنات بتتفتح على الطلب، زي باقي الموديول.
            val recitationApi = Mp3QuranV4(http)
            val recitationCatalog = Mp3QuranCatalog(recitationApi, keyValue)
            val surahAudio = SurahAudioStore.underMushafRoot(appContext.filesDir)
            val timedPlayer = TimedSurahPlayer(surahAudio, recitationApi)
            return MushafModule(
                settings = settings,
                reader = reader,
                tafsir = tafsir,
                downloadCache = MushafModuleCacheAdapter(downloader, source, cache),
                archive = archive,
                ayahinfoFile = diskStore.ayahinfoFile(MushafConfig.ARCHIVE_IMAGE_WIDTH),
                recitationCatalog = recitationCatalog,
                timedPlayer = timedPlayer,
                surahAudio = surahAudio,
                recitationApi = recitationApi,
                http = http,
            )
        }
    }
}

/**
 * Whether the Mushaf reader overlay is on screen. The reader is mounted
 * inside the worship tab, so the shell (AppHost) cannot see it from the
 * route alone; this flag is how the shell knows to hide the bottom tab
 * bar and the Ask-Rafeeq pill while the reader is open — both sat on
 * top of the page/slider in Ahmed's video. Set only by [MushafReaderHost].
 */
object MushafReaderVisibility {
    var open by mutableStateOf(false)
        private set

    /**
     * The ground the reader is painting right now (page colour, per reading mode), so the shell can paint the same
     * colour behind it. The reader's own surface starts below a strip the shell paints, and on the emulator that
     * strip was pure black over a #091D20 page: 135 rows of 61-mushaf on builds 470, 471 and 472, after three
     * different guesses at the cause. One colour, published by the screen that knows it.
     */
    var ground by mutableStateOf<androidx.compose.ui.graphics.Color?>(null)
        private set

    internal fun set(value: Boolean) { open = value }

    internal fun setGround(value: androidx.compose.ui.graphics.Color?) { ground = value }
}

private fun mushafHasNetwork(context: Context): Boolean = runCatching {
    val manager = context.getSystemService(Context.CONNECTIVITY_SERVICE) as android.net.ConnectivityManager
    manager.getNetworkCapabilities(manager.activeNetwork)
        ?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
}.getOrDefault(false)

/**
 * Mounts the new reader for [startPage] over the worship tab. The old
 * reader overlay in WorshipScreen is replaced by this host: same entry
 * (quran tab → open page), same full-screen overlay, same close.
 * Closing stops playback first — Back from the reader must never leave
 * sound running (Ahmed's clarified bug report, 2026-12-09).
 */
@Composable
fun MushafReaderHost(module: MushafModule, startPage: Int, onClose: () -> Unit) {
    val hostContext = androidx.compose.ui.platform.LocalContext.current
    DisposableEffect(Unit) {
        MushafReaderVisibility.set(true)
        // The 604-page pack starts downloading on first opening the Mushaf
        // (here and in the Mushaf section), never at app launch.
        MushafPackDownloader.startAsync(hostContext)
        onDispose { MushafReaderVisibility.set(false) }
    }
    val scope = rememberCoroutineScope()
    val reader = module.reader
    var state by remember(reader, startPage) { mutableStateOf<MushafReader.ReaderState?>(null) }
    // DIAG ONLY (main, 25 Dec): the host mounted. Removed with MushafTrace.
    androidx.compose.runtime.LaunchedEffect(startPage) { eg.rafeeq.app.mushaf.MushafTrace.hostEnter() }
    val painted = remember(reader, startPage) { java.util.concurrent.atomic.AtomicBoolean(false) }
    DisposableEffect(reader, startPage) {
        // The memory-only listener registration cannot hold the first frame
        // on a coordinate DB query or directory scan. Ignore stale states
        // from an earlier opening until the requested page starts loading.
        android.util.Log.i("MushafOpen", "host-mounted page=$startPage")
        var active = true
        var awaitingOpen = true
        val listener = object : MushafReader.Listener {
            override fun onReaderChanged(s: MushafReader.ReaderState) {
                scope.launch {
                    if (!active) return@launch
                    if (awaitingOpen) {
                        if (s.page != startPage.coerceIn(1, MushafConfig.TOTAL_PAGES) ||
                            s.pageState != MushafReader.PageState.LOADING) return@launch
                        awaitingOpen = false
                    }
                    state = s
                    eg.rafeeq.app.mushaf.MushafTrace.commit(s.pageState.name, s.page)
                }
            }
        }
        reader.addListener(listener)
        onDispose {
            eg.rafeeq.app.mushaf.MushafTrace.hostDispose()
            active = false
            // Closing the reader is the moment the resume is real (main, 25 Dec): the page on screen is the one
            // the user stopped on. Recorded before the listener goes, from the reader's own state.
            reader.recordResumeOnClose()
            reader.removeListener(listener)
            reader.stopPlayback()
        }
    }
    // The ayahinfo coordinate DB is not in the APK (Muse, 16 Dec): ~2.2 MB fetched from the pages archive. It used
    // to be fetched BEFORE the first page opened, so a slow connection held the whole reader on «جارٍ تحميل
    // المصحف…» behind a download nobody asked for (main, 25 Dec). The page opens first now and the DB follows in
    // the background, with a real progress line and three attempts 5/30/120 seconds apart - one failed fetch used
    // to cost the person long-press selection until the app was restarted.
    // Archive progress arrives on IO; StateFlow is safe there, and Compose
    // collects/updates its own state in the host context.
    val ayahinfoProgress = remember(reader, startPage) { MutableStateFlow<Float?>(null) }
    val progress by ayahinfoProgress.collectAsState()
    var manualAyahinfoRetry by remember { mutableStateOf(false) }
    LaunchedEffect(startPage) {
        // On the composition thread, not inside withContext(IO) (main, 25 Dec): openPage does no IO of its own -
        // it sets the page, emits LOADING and starts its own worker.
        reader.openPage(startPage)
        val waits = longArrayOf(5_000L, 30_000L, 120_000L)
        var attempt = 0
        while (true) {
            // Optional coordinate downloading is not a reason to probe a
            // disconnected phone repeatedly or to hold up cached reading.
            if (!withContext(Dispatchers.IO) { mushafHasNetwork(hostContext) }) {
                ayahinfoProgress.value = null
                break
            }
            val outcome = withContext(Dispatchers.IO) {
                module.ensureAyahinfoDb(forceRetry = attempt > 0) { read, total ->
                    if (total > 0) ayahinfoProgress.value = (read.toFloat() / total).coerceIn(0f, 1f)
                }
            }
            // null means "nothing to do": already on disk, or no archive in this build. Either way there is
            // nothing to wait for and no line to draw.
            android.util.Log.i("MushafWiring", "ayahinfo attempt ${attempt + 1}: ${outcome ?: "nothing to do"}")
            if (outcome == null || outcome is MushafArchive.DbFetch.Downloaded) {
                ayahinfoProgress.value = null
                // The pack may have stored the DB while we waited. Refresh optional data
                // even for a null result without reopening or changing the page.
                withContext(Dispatchers.IO) { reader.refreshOptionalState() }
                break
            }
            if (attempt >= waits.size) {
                ayahinfoProgress.value = null
                break
            }
            delay(waits[attempt])
            attempt++
        }
    }
    BackHandler {
        reader.stopPlayback()
        onClose()
    }
    val current = state
    val firstDrawProbe = Modifier.drawWithContent {
        drawContent()
        if (painted.compareAndSet(false, true)) {
            android.util.Log.i("MushafOpen", "first-draw page=$startPage state=" + (current?.pageState ?: "HOST_LOADING"))
        }
    }
    // DIAG ONLY (main, 25 Dec): the first frame the reader screen is composed.
    androidx.compose.runtime.LaunchedEffect(current) {
        current?.let { eg.rafeeq.app.mushaf.MushafTrace.drew(it.pageState.name, it.page) }
    }
    if (current != null) {
        MushafReaderScreen(
            reader = reader, settings = module.settings, state = current, tafsir = module.tafsir,
            modifier = firstDrawProbe,
            onClose = { reader.stopPlayback(); onClose() },
            onRetryAyahinfo = {
                if (!manualAyahinfoRetry) {
                    manualAyahinfoRetry = true
                    scope.launch {
                        try {
                            if (!withContext(Dispatchers.IO) { mushafHasNetwork(hostContext) }) {
                                android.widget.Toast.makeText(
                                    hostContext, WorshipChrome.tr("تحميل بيانات تحديد الآيات محتاج إنترنت."),
                                    android.widget.Toast.LENGTH_SHORT,
                                ).show()
                                return@launch
                            }
                            withContext(Dispatchers.IO) {
                                module.ensureAyahinfoDb(forceRetry = true) { read, total ->
                                    if (total > 0) ayahinfoProgress.value = (read.toFloat() / total).coerceIn(0f, 1f)
                                }
                                reader.refreshOptionalState(retryMeta = true)
                            }
                        } finally {
                            ayahinfoProgress.value = null
                            manualAyahinfoRetry = false
                        }
                    }
                }
            },
            ayahinfoProgress = progress,
        )
    } else {
        // Opaque like the reader itself: a transparent loading box let
        // the worship tab's text show through around the loading line.
        val colors = readerColors(module.settings.mode)
        Box(
            Modifier.fillMaxSize().background(colors.bg).then(firstDrawProbe),
            contentAlignment = Alignment.Center
        ) {
            Text(WorshipChrome.tr("جارٍ تحميل المصحف…"), color = colors.ink)
        }
    }
}
