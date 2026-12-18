package eg.rafeeq.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color as AColor
import android.graphics.Paint
import app.cash.paparazzi.DeviceConfig
import app.cash.paparazzi.Paparazzi
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import com.android.resources.Density
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.ui.theme.RafeeqTheme
import eg.rafeeq.app.worship.PageAyah
import eg.rafeeq.app.worship.TafsirItem
import eg.rafeeq.app.worship.ui.MushafCache
import eg.rafeeq.app.worship.ui.NoMushafCache
import eg.rafeeq.app.worship.ui.MushafPageSource
import eg.rafeeq.app.worship.ui.MushafPageText
import eg.rafeeq.app.worship.ui.MushafReaderScreen
import eg.rafeeq.app.worship.ui.MushafTafsir
import eg.rafeeq.app.worship.ui.WorshipCache
import org.junit.Rule
import org.junit.Test

/**
 * The worship review set at 320dp, light and dark per state: the five tabs populated, the mushaf tab
 * with nothing on disk and with pages cached, the reader's four states, the khatma card with a
 * reminder set, and the failure blocks that have a render path.
 */
class WorshipReviewShotTest {
    @get:Rule val paparazzi = Paparazzi(
        deviceConfig = DeviceConfig.PIXEL_5.copy(screenWidth = 320, screenHeight = 1000, density = Density.MEDIUM)
    )

    private fun both(name: String, c: @Composable () -> Unit) {
        paparazzi.snapshot("${name}_light") { RafeeqTheme { Surface(Modifier.fillMaxSize()) { c() } } }
        paparazzi.snapshot("${name}_dark") { RafeeqTheme(theme = "classic", forceDark = true) { Surface(Modifier.fillMaxSize()) { c() } } }
    }

    /** The reader ignores the app theme and has its own three palettes, so its files are named by reader mode. */
    private fun modes(name: String, c: @Composable (MemoryStore) -> Unit) {
        for ((label, key) in listOf("day" to "day", "paper" to "sepia", "night" to "night")) {
            val store = MemoryStore()
            eg.rafeeq.app.lanes.KvWorship(store).set("rafeeq_mushaf_mode", key)
            paparazzi.snapshot("${name}_$label") { RafeeqTheme { Surface(Modifier.fillMaxSize()) { c(store) } } }
        }
    }

    private val snapshotJson = "{\"dateKey\":\"2026-12-05\",\"timezone\":\"Africa/Cairo\"," +
        "\"timings\":{\"Fajr\":\"05:14\",\"Sunrise\":\"06:38\",\"Dhuhr\":\"11:47\"," +
        "\"Asr\":\"14:52\",\"Maghrib\":\"16:56\",\"Isha\":\"18:26\"}," +
        "\"hijri\":\"25-06-1448\",\"dateReadable\":\"5 ديسمبر 2026\"," +
        "\"gov\":\"القاهرة\",\"method\":{\"id\":5,\"name\":\"الهيئة المصرية العامة للمساحة\"}}"

    /** The bismillah and the first two ayahs of Al-Fatiha, so the queue and the text view have real text. */
    private val fatiha = object : MushafPageText {
        override fun page(page: Int) = eg.rafeeq.app.worship.MushafPage(
            page, 1, 1, "سُورَةُ ٱلْفَاتِحَةِ",
            listOf(
                PageAyah(1, 1, "سُورَةُ ٱلْفَاتِحَةِ", 1, "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ"),
                PageAyah(2, 1, "سُورَةُ ٱلْفَاتِحَةِ", 2, "ٱلْحَمْدُ لِلَّهِ رَبِّ ٱلْعَٰلَمِينَ"),
                PageAyah(3, 1, "سُورَةُ ٱلْفَاتِحَةِ", 3, "ٱلرَّحْمَٰنِ ٱلرَّحِيمِ")
            )
        )
    }

    private fun fakePage(): androidx.compose.ui.graphics.ImageBitmap {
        val bmp = Bitmap.createBitmap(600, 900, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(AColor.rgb(253, 250, 240))
        val paint = Paint().apply { color = AColor.rgb(30, 30, 30); strokeWidth = 3f }
        var y = 70f
        while (y < 860f) {
            c.drawLine(60f, y, 540f, y, paint)
            y += 34f
        }
        return bmp.asImageBitmap()
    }

    private val withPage = object : MushafPageSource {
        override fun page(page: Int) = fakePage()
    }

    /** Five pages on disk, the rest not. */
    private val fiveCached = object : MushafCache {
        override fun cachedPages() = 5
        override fun isCached(page: Int) = page in 1..5
        override suspend fun download(page: Int) = false
        override fun clear() {}
    }

    // 1. The five tabs, populated.

    @Test fun reviewTabPrayers() = both("review_prayers_320") {
        eg.rafeeq.app.worship.ui.WorshipScreen(
            AppServices(store = MemoryStore(mapOf(WorshipCache.SNAPSHOT_KEY to snapshotJson))),
            eg.rafeeq.app.nav.NavState()
        )
    }

    // The adhkar tab scrolls itself, so it cannot sit in the scaffold's scrolling column; the app
    // hosts it the same way the fold test does.
    @Test fun reviewTabAdhkar() = both("review_adhkar_320") {
        eg.rafeeq.app.worship.ui.AdhkarScreen(AppServices(store = MemoryStore()))
    }

    @Test fun reviewTabTasbih() = both("review_tasbih_320") {
        eg.rafeeq.app.ui.kit.ScreenScaffold("العبادات", eg.rafeeq.app.nav.NavState()) {
            eg.rafeeq.app.worship.ui.TasbihScreen(
                AppServices(store = MemoryStore(mapOf(
                    WorshipCache.TASBEEH_TARGET_KEY to "100",
                    WorshipCache.TASBEEH_COUNT_KEY to "45"
                )))
            )
        }
    }

    @Test fun reviewTabListen() = both("review_listen_320") {
        eg.rafeeq.app.ui.kit.ScreenScaffold("العبادات", eg.rafeeq.app.nav.NavState()) {
            eg.rafeeq.app.worship.ui.ListenScreen(AppServices(store = MemoryStore()))
        }
    }

    @Test fun reviewMushafSettings() = both("review_mushaf_settings_320") {
        eg.rafeeq.app.ui.kit.ScreenScaffold("العبادات", eg.rafeeq.app.nav.NavState()) {
            eg.rafeeq.app.worship.ui.MushafScreen(AppServices(store = MemoryStore()), cache = fiveCached, startSettingsOpen = true, startQuery = "ال", startDownload = Triple(212, 604, 3))
        }
    }

    @Test fun reviewListenErrors() = both("review_listen_errors_320") {
        eg.rafeeq.app.ui.kit.ScreenScaffold("العبادات", eg.rafeeq.app.nav.NavState()) {
            eg.rafeeq.app.worship.ui.ListenScreen(
                AppServices(store = MemoryStore()),
                startError = eg.rafeeq.app.worship.ui.ListenCopy.SURAH_CHECK_CONNECTION,
                startRadioError = eg.rafeeq.app.worship.ui.ListenCopy.RADIO_TIMEOUT
            )
        }
    }

    // 2. The mushaf tab, after a page is on disk and before anything is.

    @Test fun reviewMushafDownloaded() = both("review_mushaf_cached_320") {
        eg.rafeeq.app.ui.kit.ScreenScaffold("العبادات", eg.rafeeq.app.nav.NavState()) {
            eg.rafeeq.app.worship.ui.MushafScreen(AppServices(store = MemoryStore()), cache = fiveCached)
        }
    }

    @Test fun reviewMushafEmpty() = both("review_mushaf_empty_320") {
        eg.rafeeq.app.ui.kit.ScreenScaffold("العبادات", eg.rafeeq.app.nav.NavState()) {
            // The empty-cache state, deliberately: the screen takes its cache from the caller now, and
            // this shot is the nothing-cached banner, so the empty double is passed explicitly.
            eg.rafeeq.app.worship.ui.MushafScreen(AppServices(store = MemoryStore()), cache = NoMushafCache)
        }
    }

    // 3. The reader's four states.

    @Test fun reviewReaderPage() = modes("reader_page_320") { s ->
        MushafReaderScreen(AppServices(store = s), startPage = 42, pages = withPage, onClose = {})
    }

    @Test fun reviewReaderMissing() = modes("reader_missing_320") { s ->
        MushafReaderScreen(AppServices(store = s), startPage = 42, onClose = {})
    }

    @Test fun reviewReaderText() = modes("reader_text_320") { s ->
        MushafReaderScreen(AppServices(store = s), startPage = 1, text = fatiha, onClose = {})
    }

    @Test fun reviewReaderPlaying() = modes("reader_playing_320") { s ->
        MushafReaderScreen(AppServices(store = s), startPage = 1, text = fatiha, startPlaying = true, onClose = {})
    }

    private val twoTafsir = object : MushafTafsir {
        override fun items(page: Int, edition: String) = listOf(
            TafsirItem(1, 1, "الفاتحة", "بِسْمِ ٱللَّهِ ٱلرَّحْمَٰنِ ٱلرَّحِيمِ", "أي أبتدئ قراءتي مستعيناً باسم الله."),
            TafsirItem(2, 1, "الفاتحة", "ٱلْحَمْدُ لِلَّهِ رَبِّ ٱلْعَٰلَمِينَ", "الثناء على الله بصفاتها التي كلها كمال.")
        )
    }

    @Test fun reviewReaderTafsir() = modes("reader_tafsir_320") { s ->
        MushafReaderScreen(
            AppServices(store = s), startPage = 1, text = fatiha,
            tafsir = twoTafsir, openTafsirOnStart = true, onClose = {}
        )
    }

    // 4. The khatma card with the reminder time filled in.

    // 5. The failure blocks that have a render path.

    /**
     * The prayers refresh failure, rendered as the block itself: the live path sets `failed` from a
     * refresh coroutine after a fetch, and a snapshot cannot pump that coroutine.
     */
    @Test fun reviewFailPrayers() = both("review_fail_prayers_320") {
        // Hosted the way the screen places it: inline in the scaffold's column, full width with 8dp padding.
        eg.rafeeq.app.ui.kit.ScreenScaffold("العبادات", eg.rafeeq.app.nav.NavState()) {
            eg.rafeeq.app.ui.kit.ErrorStateCompact("المواقيت ما اتحدثتش.", onRetry = {}, retryLabel = "جرّب تاني")
        }
    }

    /** The tafsir sheet when the fetch comes back empty. */
    @Test fun reviewFailTafsir() = both("review_fail_tafsir_320") {
        MushafReaderScreen(
            AppServices(store = MemoryStore()), startPage = 1, text = fatiha,
            tafsir = object : MushafTafsir {
                override fun items(page: Int, edition: String) = emptyList<TafsirItem>()
            },
            openTafsirOnStart = true, onClose = {}
        )
    }
}

