package eg.rafeeq.app.mushaf

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import eg.rafeeq.app.core.AndroidHttp
import eg.rafeeq.app.datapacks.DataPackUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean

/**
 * First-open Mushaf auto-download (Ahmed final decision, 2026-12-11).
 *
 * Started on first opening the Mushaf (section/MushafScreen or reader),
 * never at app launch (Muse review 2026-12-14); cheap when done: it counts
 * valid pages in filesDir/mushaf (app-private storage that survives APK
 * updates — an update therefore never re-downloads the pack) and exits
 * when the pack is complete and current. Otherwise it downloads/resumes
 * page by page through the existing verified pipeline ([MushafDownloader]
 * -> byte-range archive, CRC + PNG magic per page, atomic write), so a
 * partial pack is usable page by page as pages arrive and an interrupted
 * download resumes where it stopped. Never blocks launch or home.
 *
 * Version: the data-packs manifest may carry a `mushaf-pages` entry; only
 * its version field is read here (pages always come from the pinned
 * archive). A newer version refreshes page by page, replacing a page
 * only after its replacement verifies — working pages are never deleted
 * first. No manifest (hosting not up yet) = baseline version, download
 * still happens. Identical behavior in website and Play variants.
 */
object MushafPackDownloader {

    sealed interface State {
        data object Idle : State
        data class Downloading(val done: Int, val total: Int, val failed: Int) : State
        data class Complete(val cachedPages: Int) : State
        data class Incomplete(val cachedPages: Int, val failed: Int) : State
    }

    private val _state = MutableStateFlow<State>(State.Idle)
    val state: StateFlow<State> = _state

    private val running = AtomicBoolean(false)
    private const val PREFS = "mushaf_pack"
    private const val KEY_VERSION = "installed_version"

    /** Fire-and-forget from the Mushaf section/reader (MushafScreen's first open); safe on every open / to call again. */
    fun startAsync(context: Context) {
        val appContext = context.applicationContext
        if (!running.compareAndSet(false, true)) return
        CoroutineScope(Dispatchers.IO).launch {
            try {
                run(appContext)
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (_: Exception) {
                val cached = runCatching { MushafCache(MushafDiskStore(File(appContext.filesDir, "mushaf"))).countCachedPages() }.getOrDefault(0)
                _state.value = State.Incomplete(cached, 1)
            } finally {
                running.set(false)
            }
        }
    }

    /** Retry control from the Mushaf section: same path, user-initiated. */
    fun retry(context: Context) = startAsync(context)

    private suspend fun run(context: Context) {
        val diskStore = MushafDiskStore(File(context.filesDir, "mushaf"))
        val cache = MushafCache(diskStore)
        val cachedBefore = cache.countCachedPages()
        val prefs = eg.rafeeq.app.storage.SealedPrefs.of(context, PREFS)
        val installedVersion = prefs.getInt(KEY_VERSION, 0)
        if (!hasNetwork(context)) {
            _state.value = if (cachedBefore >= MushafConfig.TOTAL_PAGES) State.Complete(cachedBefore)
                else State.Incomplete(cachedBefore, 0)
            return
        }
        val manifestVersion = manifestVersion()

        when (MushafPackLogic.decide(cachedBefore, MushafConfig.TOTAL_PAGES, installedVersion, manifestVersion)) {
            MushafPackLogic.Action.NONE -> {
                _state.value = State.Complete(cachedBefore)
                return
            }
            MushafPackLogic.Action.DOWNLOAD, MushafPackLogic.Action.RESUME -> {
                val downloader = buildDownloader(context, diskStore, cache)
                _state.value = State.Downloading(cachedBefore, MushafConfig.TOTAL_PAGES, 0)
                val result = downloader.downloadRange(1, MushafConfig.TOTAL_PAGES, attempts = 2, shouldContinue = { hasNetwork(context) }) { progress ->
                    _state.value = State.Downloading(progress.done, progress.total, progress.failed)
                }
                finish(context, cache, installedVersion, manifestVersion, result.failed + (result.total - result.done))
            }
            MushafPackLogic.Action.REFRESH -> {
                val source = buildSource(context, diskStore)
                var replaced = 0
                var failed = 0
                _state.value = State.Downloading(0, MushafConfig.TOTAL_PAGES, 0)
                for (page in 1..MushafConfig.TOTAL_PAGES) {
                    if (!hasNetwork(context)) break
                    // Archive fetch verifies CRC + PNG magic and writes
                    // atomically; on failure the working page stays.
                    when (source.fetchArchivePage(page)) {
                        is MushafArchive.PageFetch.Ready -> replaced++
                        else -> failed++
                    }
                    _state.value = State.Downloading(replaced + failed, MushafConfig.TOTAL_PAGES, failed)
                }
                finish(context, cache, installedVersion, manifestVersion, failed + (MushafConfig.TOTAL_PAGES - replaced - failed))
            }
        }
    }

    private fun hasNetwork(context: Context): Boolean = runCatching {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        cm.getNetworkCapabilities(cm.activeNetwork)?.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
    }.getOrDefault(false)

    private fun finish(
        context: Context,
        cache: MushafCache,
        installedVersion: Int,
        manifestVersion: Int,
        failed: Int,
    ) {
        val cached = cache.countCachedPages()
        val version = MushafPackLogic.versionAfterRun(
            cached, MushafConfig.TOTAL_PAGES, installedVersion, manifestVersion, failed,
        )
        if (version > installedVersion) {
            eg.rafeeq.app.storage.SealedPrefs.of(context, PREFS).putInt(KEY_VERSION, version)
        }
        _state.value =
            if (cached >= MushafConfig.TOTAL_PAGES && failed <= 0) State.Complete(cached)
            else State.Incomplete(cached, failed)
    }

    /** Manifest version for the Mushaf pack, or baseline when unreachable. */
    private suspend fun manifestVersion(): Int = runCatching {
        val json = AndroidHttp().getJson(DataPackUpdater.MANIFEST_PATH) ?: return MushafPackLogic.BASELINE_VERSION
        val manifest = DataPackUpdater.parseManifest(json) ?: return MushafPackLogic.BASELINE_VERSION
        manifest.packs.firstOrNull { it.id == MushafPackLogic.PACK_ID }?.version
            ?: MushafPackLogic.BASELINE_VERSION
    }.getOrDefault(MushafPackLogic.BASELINE_VERSION)

    private fun buildArchive(context: Context, diskStore: MushafDiskStore): MushafArchive? = try {
        val json = context.assets.open("data/mushaf-page-offsets.json")
            .bufferedReader(Charsets.UTF_8).use { it.readText() }
        MushafArchiveTable.parse(json)?.let { MushafArchive(MushafHttpClient(), diskStore, it) }
    } catch (_: Exception) {
        null
    }

    private fun buildSource(context: Context, diskStore: MushafDiskStore): MushafPageSource =
        MushafPageSource(
            MushafHttpClient(), diskStore,
            context.resources.displayMetrics.widthPixels,
            buildArchive(context, diskStore),
        )

    private fun buildDownloader(
        context: Context,
        diskStore: MushafDiskStore,
        cache: MushafCache,
    ): MushafDownloader =
        MushafDownloader(MushafHttpClient(), buildSource(context, diskStore), cache, diskStore)
}
