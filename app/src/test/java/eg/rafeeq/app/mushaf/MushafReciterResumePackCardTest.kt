package eg.rafeeq.app.mushaf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * 2026-12-15 Mushaf fixes:
 * 1) the reciter select actually drives ayah recitation,
 * 2) the download card updates while downloading and hides on completion,
 * 3) last-read page/ayah is saved offline and restored without network.
 */
class MushafReciterResumePackCardTest {

    private class MapStore : MushafKeyValue {
        val map = mutableMapOf<String, String>()
        override fun get(key: String): String? = map[key]
        override fun set(key: String, value: String) { map[key] = value }
        override fun remove(key: String) { map.remove(key) }
    }

    private fun settings(store: MapStore) =
        MushafSettings(store, object : MushafClock {
            override fun nowMillis(): Long = 1_700_000_000_000L
        })

    // ---- 1) Reciter selection -------------------------------------------

    @Test fun savedReciterIsWhatSettingsReturns() {
        val store = MapStore()
        store.set("rafeeq_reciter", "ar.sudais")
        assertEquals("ar.sudais", settings(store).reciterId)
    }

    @Test fun unsetOrUnknownReciterFallsBackToDefault() {
        val store = MapStore()
        assertEquals(MushafReciters.default().id, settings(store).reciterId)
        store.set("rafeeq_reciter", "ar.not-a-reciter")
        assertEquals(MushafReciters.default().id, settings(store).reciterId)
    }

    @Test fun legacyReciterIdResolvesToCanonical() {
        val store = MapStore()
        store.set("rafeeq_reciter", "ar.husary-muallim")
        assertEquals("ar.husary-muallim-128kbps", settings(store).reciterId)
    }

    @Test fun settingReciterPersistsCanonicalIdUnderSelectKey() {
        val store = MapStore()
        settings(store).reciterId = "ar.ghamdi"
        assertEquals("ar.ghamadi-40kbps", store.get("rafeeq_reciter"))
    }

    @Test fun selectedReciterChangesAyahAudioUrl() {
        val store = MapStore()
        val settings = settings(store)
        val engine = object : MushafAudioEngine {
            var queue: List<MushafPlaybackController.Track> = emptyList()
            var artist: String = ""
            override fun play(queue: List<MushafPlaybackController.Track>, artist: String): Boolean {
                this.queue = queue; this.artist = artist; return true
            }
            override fun pause() {}
            override fun resume() {}
            override fun stop() {}
            override fun appendQueue(tracks: List<MushafPlaybackController.Track>) {}
        }
        val playback = MushafPlaybackController(engine)
        val ayahs = listOf(
            MushafAyahinfo.PageAyah(255, 2, "البقرة", 262, "…"),
            MushafAyahinfo.PageAyah(256, 2, "البقرة", 263, "…"),
        )
        store.set("rafeeq_reciter", "ar.sudais")
        assertTrue(playback.playFromAyah(settings.reciterId, 42, ayahs, 0))
        val sudaisUrl = engine.queue.first().url
        assertTrue(sudaisUrl, sudaisUrl.contains("Abdurrahmaan_As-Sudais"))
        assertTrue(sudaisUrl.endsWith("002255.mp3"))

        store.set("rafeeq_reciter", "ar.alafasy")
        assertTrue(playback.playFromAyah(settings.reciterId, 42, ayahs, 0))
        val alafasyUrl = engine.queue.first().url
        assertTrue(alafasyUrl, alafasyUrl.contains("Alafasy"))
        assertFalse(sudaisUrl == alafasyUrl)
    }

    // ---- 2) Download card ------------------------------------------------

    @Test fun cardHidesOnCompleteEvenWithStaleSnapshot() {
        // The bug: snapshot taken at composition (0 cached), download
        // completes behind it, card stayed up offering a retry.
        assertFalse(
            MushafPackLogic.showDownloadCard(
                snapshotCached = 0, statePages = 604,
                downloading = false, complete = true,
            )
        )
        assertFalse(
            MushafPackLogic.showDownloadCard(
                snapshotCached = 604, statePages = null,
                downloading = false, complete = false,
            )
        )
    }

    @Test fun cardShowsWhileDownloadingAndWhenIncomplete() {
        assertTrue(
            MushafPackLogic.showDownloadCard(
                snapshotCached = 0, statePages = 300,
                downloading = true, complete = false,
            )
        )
        assertTrue(
            MushafPackLogic.showDownloadCard(
                snapshotCached = 300, statePages = 300,
                downloading = false, complete = false,
            )
        )
        assertTrue(
            MushafPackLogic.showDownloadCard(
                snapshotCached = 0, statePages = null,
                downloading = false, complete = false,
            )
        )
    }

    @Test fun effectiveCachedTakesFresherLiveCount() {
        assertEquals(300, MushafPackLogic.effectiveCachedPages(0, 300))
        assertEquals(604, MushafPackLogic.effectiveCachedPages(12, 604))
        assertEquals(12, MushafPackLogic.effectiveCachedPages(12, null))
        assertEquals(604, MushafPackLogic.effectiveCachedPages(999, null))
        assertEquals(0, MushafPackLogic.effectiveCachedPages(-5, null))
    }

    // ---- 3) Last-read page/ayah, offline --------------------------------

    @Test fun markReadWritesEveryKeySurfacesRead() {
        val store = MapStore()
        settings(store).markRead(page = 42, surahNum = 2, surahNameAr = "البقرة", ayah = 255)
        assertEquals("42", store.get("rafeeq_last_mushaf_page"))
        val wird = store.get("rfq_wird_last_read")!!
        assertTrue(wird, wird.contains("\"page\":42"))
        assertTrue(wird, wird.contains("\"surahNum\":2"))
        assertTrue(wird, wird.contains("\"ayah\":255"))
        val resume = settings(store).readResume()!!
        assertEquals(42, resume.page)
        assertEquals(2, resume.surahNum)
        assertEquals("البقرة", resume.surahNameAr)
        assertEquals(255, resume.ayah)
    }

    @Test fun offlinePageTurnKeepsAyahOnSamePageAndDropsItOnNewPage() {
        val store = MapStore()
        val s = settings(store)
        s.markRead(42, 2, "البقرة", 255)
        // Reopening the same page offline (no name, no ayah) keeps both.
        s.markRead(42, 2, "")
        assertEquals(255, s.readResume()!!.ayah)
        assertEquals("البقرة", s.readResume()!!.surahNameAr)
        // Turning to a new page must not carry the old page's ayah.
        s.markRead(43, 2, "")
        assertEquals(43, s.readResume()!!.page)
        assertEquals(0, s.readResume()!!.ayah)
        assertEquals("البقرة", s.readResume()!!.surahNameAr)
    }

    @Test fun resumeReadsSectionWrittenWirdJson() {
        // Exactly what MushafScreen/WirdResumeReader writes on open.
        val store = MapStore()
        store.set(
            "rfq_wird_last_read",
            "{\"page\":100,\"surahNum\":4,\"surahName\":\"النساء\",\"at\":1700000000000}"
        )
        val resume = settings(store).readResume()!!
        assertEquals(100, resume.page)
        assertEquals(4, resume.surahNum)
        assertEquals("النساء", resume.surahNameAr)
        assertEquals(100, settings(store).resumePage())
    }

    @Test fun resumeStillReadsLegacyPipeRecord() {
        val store = MapStore()
        store.set("rafeeq_wird_read", "50|3|آل عمران|1700000000000")
        val resume = settings(store).readResume()!!
        assertEquals(50, resume.page)
        assertEquals(3, resume.surahNum)
        assertEquals(0, resume.ayah)
    }

    @Test fun freshInstallHasNoResume() {
        assertNull(settings(MapStore()).readResume())
        assertEquals(0, settings(MapStore()).resumePage())
    }

    @Test fun bookmarksReadBothCommaAndJsonFormats() {
        val store = MapStore()
        store.set("rafeeq_mushaf_bookmarks", "[42,100]")
        assertEquals(listOf(42, 100), settings(store).bookmarks())
        store.set("rafeeq_mushaf_bookmarks", "42,100")
        assertEquals(listOf(42, 100), settings(store).bookmarks())
    }

    // ---- Reader-level: offline open saves, reopen restores ---------------

    private class TempStore(private val root: File) : MushafFileStore {
        override fun pageFile(page: Int, format: MushafPageFormat): File =
            File(root, "page-$page.${format.extension}").apply { parentFile?.mkdirs() }
        override fun ayahinfoFile(width: Int): File = File(root, "ayahinfo-$width.db")
        override fun listPageFiles(): List<File> = root.listFiles()?.toList() ?: emptyList()
        override fun clearAll(): Boolean = root.deleteRecursively()
    }

    private fun readerWith(
        store: MapStore,
        root: File,
        fileStore: MushafFileStore = TempStore(root),
        availability: () -> Boolean = { false },
        networkCalls: AtomicInteger? = null,
        meta: (Int) -> MushafAyahinfo.PageMeta?,
    ): MushafReader {
        val http = object : MushafHttp {
            override fun head(url: String, timeoutMs: Int): HttpHeadResult {
                networkCalls?.incrementAndGet()
                return HttpHeadResult(-1, null, null)
            }
            override fun get(url: String, rangeStart: Long?, rangeEnd: Long?, timeoutMs: Int): HttpGetResult {
                networkCalls?.incrementAndGet()
                return HttpGetResult(-1, null, null)
            }
        }
        val cache = MushafCache(fileStore)
        val source = MushafPageSource(http, fileStore, 1080, null)
        val downloader = MushafDownloader(http, source, cache, fileStore)
        val ayahinfo = object : MushafAyahinfo.AyahinfoStore {
            override fun isAvailable() = availability()
            override fun highlightsForPage(page: Int) = emptyList<MushafAyahinfo.AyahHighlight>()
            override fun glyphsForPage(page: Int) = emptyList<MushafAyahinfo.AyahGlyph>()
            override fun hitTest(page: Int, xPx: Float, yPx: Float): MushafAyahinfo.AyahHit? = null
        }
        val engine = object : MushafAudioEngine {
            override fun play(queue: List<MushafPlaybackController.Track>, artist: String) = true
            override fun pause() {}
            override fun resume() {}
            override fun stop() {}
            override fun appendQueue(tracks: List<MushafPlaybackController.Track>) {}
        }
        return MushafReader(
            downloader, source, cache, settings(store), ayahinfo,
            MushafPlaybackController(engine), meta,
        )
    }

    private fun seedCachedPage(root: File, page: Int) {
        val file = TempStore(root).pageFile(page, MushafPageFormat.PNG)
        val pngMagic = byteArrayOf(
            0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A,
        )
        file.writeBytes(pngMagic + ByteArray(4_000))
    }

    private fun await(description: String, timeoutMs: Long = 5_000, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return
            Thread.sleep(20)
        }
        throw AssertionError("timed out waiting for: $description")
    }

    @Test fun openingCachedPageOfflineSavesLastReadPage() {
        val root = Files.createTempDirectory("mushaf-test").toFile()
        try {
            seedCachedPage(root, 42)
            val store = MapStore()
            // Meta fetch fails (offline): the page must still be saved.
            val reader = readerWith(store, root) { null }
            reader.openPage(42)
            await("last-read page saved offline") {
                settings(store).readResume()?.page == 42
            }
            assertEquals("42", store.get("rafeeq_last_mushaf_page"))
            // A fresh reader (app reopened, still offline) starts there.
            val reopened = readerWith(store, root) { null }
            assertEquals(42, reopened.page)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun cachedPageOneReadyBeforeSlowOptionalDbWith529PagesAndNoNetwork() {
        val root = Files.createTempDirectory("mushaf-offline-529").toFile()
        val dbEntered = CountDownLatch(1)
        val dbMayFinish = CountDownLatch(1)
        val warmCacheChecked = CountDownLatch(1)
        val caller = Thread.currentThread()
        val callerDiskAccess = AtomicInteger()
        val callerDbAccess = AtomicInteger()
        val networkCalls = AtomicInteger()
        var openedReader: MushafReader? = null
        try {
            (1..529).forEach { seedCachedPage(root, it) }
            val realStore = TempStore(root)
            val threadCheckedStore = object : MushafFileStore by realStore {
                override fun pageFile(page: Int, format: MushafPageFormat): File {
                    if (Thread.currentThread() == caller) callerDiskAccess.incrementAndGet()
                    if (page == 2 && Thread.currentThread().name == "MushafWarm-1") warmCacheChecked.countDown()
                    return realStore.pageFile(page, format)
                }
            }
            val reader = readerWith(MapStore(), root, threadCheckedStore, {
                if (Thread.currentThread() == caller) {
                    callerDbAccess.incrementAndGet()
                } else {
                    dbEntered.countDown()
                    dbMayFinish.await() // test finally always releases this latch
                }
                false // no ayahinfo DB available
            }, networkCalls) { null } // no page-meta source in this fixture
            openedReader = reader
            val latest = AtomicReference<MushafReader.ReaderState?>(null)
            reader.addListener(object : MushafReader.Listener {
                override fun onReaderChanged(state: MushafReader.ReaderState) { latest.set(state) }
            })
            assertEquals("registration must not validate cached files", 0, callerDiskAccess.get())
            assertEquals("registration must not query the optional DB", 0, callerDbAccess.get())
            reader.openPage(1)
            assertEquals("opening must not scan on the caller/main thread", 0, callerDiskAccess.get())
            assertEquals("opening must not query DB on caller/main thread", 0, callerDbAccess.get())
            assertTrue("optional availability worker was reached", dbEntered.await(20, TimeUnit.SECONDS))
            // This is the key regression: READY has already been delivered
            // while the optional DB worker is deliberately blocked.
            assertEquals(MushafReader.PageState.READY, latest.get()?.pageState)
            assertEquals(1, latest.get()?.page)
            assertEquals(realStore.pageFile(1, MushafPageFormat.PNG), latest.get()?.pageFile)
            assertFalse(latest.get()!!.highlightsAvailable)
            assertEquals(0, networkCalls.get())
            // The worker cannot enter the deliberately blocked optional DB
            // before publishing the exact count; no timeouts release the latch.
            assertEquals("count before optional DB, " + reader.countDiagnostics(), 529, latest.get()?.cachedCount)
            assertTrue("next cached page was checked without a probe", warmCacheChecked.await(5, TimeUnit.SECONDS))
            dbMayFinish.countDown()
            // Missing metadata triggers the real diagnostic Log.w path. The
            // worker must finish and publish metaFailed after logging too.
            await("metadata failure published with READY and count", 20_000) {
                latest.get()?.let { it.metaFailed && it.pageState == MushafReader.PageState.READY && it.cachedCount == 529 } == true
            }
            assertEquals("cached page and next cached page make no HTTP request", 0, networkCalls.get())
        } finally {
            dbMayFinish.countDown()
            openedReader?.stopPlayback()
            root.deleteRecursively()
        }
    }

    @Test fun failedCountScanIsErrorNotFalseOfflineEmpty() {
        val root = Files.createTempDirectory("mushaf-count-failed").toFile()
        try {
            val actual = TempStore(root)
            val broken = object : MushafFileStore by actual {
                override fun pageFile(page: Int, format: MushafPageFormat): File {
                    if (page == 2) throw java.io.IOException("fixture: directory read failed")
                    return actual.pageFile(page, format)
                }
            }
            val reader = readerWith(MapStore(), root, broken) { null }
            val latest = AtomicReference<MushafReader.ReaderState?>(null)
            reader.addListener(object : MushafReader.Listener {
                override fun onReaderChanged(state: MushafReader.ReaderState) { latest.set(state) }
            })
            reader.openPage(1)
            await("missing page and unknown count publish an error") {
                latest.get()?.pageState == MushafReader.PageState.ERROR
            }
            assertEquals(0, latest.get()?.cachedCount)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun failedCountScanPreservesPriorKnownCount() {
        val root = Files.createTempDirectory("mushaf-count-known").toFile()
        try {
            seedCachedPage(root, 1)
            val actual = TempStore(root)
            val fail = AtomicBoolean(false)
            val store = object : MushafFileStore by actual {
                override fun pageFile(page: Int, format: MushafPageFormat): File {
                    if (page == 2 && fail.get()) throw java.io.IOException("fixture: directory read failed")
                    return actual.pageFile(page, format)
                }
            }
            val reader = readerWith(MapStore(), root, store) { null }
            val latest = AtomicReference<MushafReader.ReaderState?>(null)
            reader.addListener(object : MushafReader.Listener {
                override fun onReaderChanged(state: MushafReader.ReaderState) { latest.set(state) }
            })
            reader.openPage(1)
            await("one cached page counted and optional metadata failed") {
                latest.get()?.let { it.pageState == MushafReader.PageState.READY && it.cachedCount == 1 && it.metaFailed } == true
            }
            fail.set(true)
            reader.openPage(3)
            await("unknown new scan remains recoverable") {
                latest.get()?.let { it.page == 3 && it.pageState == MushafReader.PageState.ERROR } == true
            }
            assertEquals(1, latest.get()?.cachedCount)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun failedPageOpenDoesNotSavePosition() {
        val root = Files.createTempDirectory("mushaf-test").toFile()
        try {
            val store = MapStore()
            val reader = readerWith(store, root) { null }
            reader.openPage(42) // nothing cached, no network: never displayed
            Thread.sleep(400)
            assertNull(settings(store).readResume())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun savedAyahIsRestoredAsActiveIndexWhenMetaArrives() {
        val root = Files.createTempDirectory("mushaf-test").toFile()
        try {
            seedCachedPage(root, 42)
            val store = MapStore()
            settings(store).markRead(42, 2, "البقرة", 255)
            val meta = MushafAyahinfo.PageMeta(
                page = 42, juz = 3, firstSurah = 2, firstSurahNameAr = "البقرة",
                ayahs = listOf(
                    MushafAyahinfo.PageAyah(254, 2, "البقرة", 261, "…"),
                    MushafAyahinfo.PageAyah(255, 2, "البقرة", 262, "…"),
                    MushafAyahinfo.PageAyah(256, 2, "البقرة", 263, "…"),
                ),
            )
            val reader = readerWith(store, root) { meta }
            val latest = AtomicReference<MushafReader.ReaderState?>(null)
            reader.addListener(object : MushafReader.Listener {
                override fun onReaderChanged(state: MushafReader.ReaderState) { latest.set(state) }
            })
            reader.openPage(42)
            await("active ayah restored") { latest.get()?.activeAyahIndex == 1 }
            // And the saved ayah survives the reopen's own markRead calls.
            await("ayah still saved") { settings(store).readResume()?.ayah == 255 }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun playbackButtonsReportImmediateStartFailureWithoutMeta() {
        val root = Files.createTempDirectory("mushaf-no-meta").toFile()
        try {
            val reader = readerWith(MapStore(), root) { null }
            assertFalse(reader.togglePlayback())
            assertFalse(reader.playFromPageStart())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun readerCurrentReciterIdIsBackedBySelectKey() {
        val root = Files.createTempDirectory("mushaf-test").toFile()
        try {
            val store = MapStore()
            store.set("rafeeq_reciter", "ar.sudais")
            val reader = readerWith(store, root) { null }
            assertEquals("ar.sudais", reader.currentReciterId)
            // Changing the select after the reader exists takes effect.
            store.set("rafeeq_reciter", "ar.alafasy")
            assertEquals("ar.alafasy", reader.currentReciterId)
            reader.currentReciterId = "ar.dussary"
            assertEquals("ar.dussary", store.get("rafeeq_reciter"))
        } finally {
            root.deleteRecursively()
        }
    }
}
