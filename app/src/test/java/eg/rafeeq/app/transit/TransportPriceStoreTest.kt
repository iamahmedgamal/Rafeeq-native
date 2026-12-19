package eg.rafeeq.app.transit

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * The store's own rules, end to end but without Android: what a refresh installs, what a screen reads afterwards,
 * and what happens to a batch that turns out to be wrong or that the network cannot serve.
 *
 * The asset floor here is a fake [TransportPriceSource] with its own dates, so a fallback is visible in the answer
 * (the bundled day) instead of being guessed at.
 */
class TransportPriceStoreTest {

    private lateinit var root: File
    private lateinit var disk: TransportPriceDisk

    private class FakeAssets(
        private val index: TransportPrices.Index,
        private val chunks: Map<String, List<JMap>>,
    ) : TransportPriceSource {
        override fun index(): TransportPrices.Index = index
        override fun rows(mode: String, file: String): List<JMap> = chunks["$mode/$file"] ?: emptyList()
    }

    private class FakeHttp(val files: MutableMap<String, ByteArray>) : TransportPriceHttp {
        var requests = 0
        override fun get(path: String): ByteArray? {
            requests++
            return files[path]
        }
    }

    private class MapStamp : TransportPriceStamp {
        var value = 0L
        override fun last(): Long = value
        override fun write(now: Long) {
            value = now
        }
    }

    private val published = """
        {
          "meta": { "sets": {
            "buses": { "travelDate": "2026-12-19", "fetchedAt": "2026-12-18" },
            "trains": { "travelDate": "2026-12-19", "fetchedAt": "2026-12-18" }
          } },
          "trains": { "origins": [ { "origin": "ابوتشت", "file": "train-01.json", "rows": 2 } ] },
          "buses": { "dates": ["2026-12-19"], "total": 1, "sets": { "2026-12-19": {
            "travelDate": "2026-12-19", "fetchedAt": "2026-12-18", "total": 1,
            "origins": [ { "origin": "ابو قرقاص", "file": "bus-1219-01.json", "rows": 1 } ]
          } } }
        }
    """.trimIndent()

    private val bundled = """
        {
          "meta": { "sets": {
            "buses": { "travelDate": "2026-12-09", "fetchedAt": "2026-12-08" },
            "trains": { "travelDate": "2026-12-09", "fetchedAt": "2026-12-08" }
          } },
          "trains": { "origins": [ { "origin": "ابوتشت", "file": "train-01.json", "rows": 1 } ] },
          "buses": { "dates": ["2026-12-09"], "total": 1, "sets": { "2026-12-09": {
            "travelDate": "2026-12-09", "fetchedAt": "2026-12-08", "total": 1,
            "origins": [ { "origin": "ابو قرقاص", "file": "bus-1219-01.json", "rows": 1 } ]
          } } }
        }
    """.trimIndent()

    private fun trainRows(date: String, count: Int = 2): String =
        (1..count).joinToString(",", "[", "]") { i ->
            """{"id":"t$i","operator":"ENR","originAr":"ابوتشت","destinationAr":"ادفو","departAr":"0$i:00","priceTravelDate":"$date","priceFetchedAt":"2026-12-18","startFrom":${50 + i}}"""
        }

    private fun busRows(date: String): String =
        """[{"id":"b1","operator":"Go Bus","originAr":"ابو قرقاص","destinationAr":"الجيزة","priceTravelDate":"$date","priceFetchedAt":"2026-12-18","startFrom":250}]"""

    private fun assetsSource(indexText: String = bundled): TransportPriceSource {
        val index = TransportPriceBatch.parseIndex(indexText)!!
        return FakeAssets(
            index,
            mapOf(
                "train/train-01.json" to (MiniJson.parse(trainRows("2026-12-09", 1)) as List<*>).filterIsInstance<JMap>(),
                "bus/bus-1219-01.json" to (MiniJson.parse(busRows("2026-12-09")) as List<*>).filterIsInstance<JMap>(),
            ),
        )
    }

    private fun publishedFiles(
        indexText: String = published,
        trainChunk: String = trainRows("2026-12-19"),
    ): FakeHttp = FakeHttp(
        mutableMapOf(
            TransportPriceBatch.INDEX_PATH to indexText.toByteArray(),
            TransportPriceBatch.chunkPath("train", "train-01.json") to trainChunk.toByteArray(),
            TransportPriceBatch.chunkPath("bus", "bus-1219-01.json") to busRows("2026-12-19").toByteArray(),
        ),
    )

    @Before fun setUp() {
        root = Files.createTempDirectory("transportPricesStore").toFile()
        disk = TransportPriceDisk(root)
    }

    @After fun tearDown() {
        root.deleteRecursively()
    }

    private fun store(http: TransportPriceHttp, assets: TransportPriceSource = assetsSource(), clock: () -> Long = { 1_000L }) =
        TransportPriceStore.forTest(assets, disk, http, MapStamp(), clock)

    @Test fun beforeAnyRefreshTheBundledSnapshotAnswers() {
        val store = store(publishedFiles())
        assertEquals("2026-12-09", store.index().datesFor("train").travelDate)
        assertEquals("2026-12-09", store.index().datesFor("bus").travelDate)
        assertNull(disk.currentKey())
    }

    @Test fun aRefreshInstallsThePublishedBatchAndTheScreensReadIt() {
        val first = store(publishedFiles())
        assertTrue(first.refresh())
        assertEquals("2026-12-19", first.index().datesFor("train").travelDate)
        assertEquals("2026-12-19", first.index().datesFor("bus").travelDate)

        val rows = first.rows("train", "train-01.json")
        assertEquals(2, rows.size)
        assertEquals("2026-12-19", rows.first()["priceTravelDate"])

        // Downloaded once: a store over the same disk serves the chunk with no request at all.
        val quiet = FakeHttp(mutableMapOf())
        val second = store(quiet)
        assertEquals(2, second.rows("train", "train-01.json").size)
        assertEquals(0, quiet.requests)
    }

    @Test fun aChunkTheNetworkCannotServeFallsBackToTheBundledSnapshotWithItsOwnDates() {
        val http = publishedFiles()
        val store = store(http)
        assertTrue(store.refresh())
        // The device goes offline. The refresh stored the probe chunk (the one-row bus file), so the train chunk
        // is the one this read has to fetch — and cannot.
        http.files.clear()
        var failed = false
        try {
            store.rows("train", "train-01.json")
        } catch (e: IllegalStateException) {
            failed = true
        }
        assertTrue("an unservable chunk must fail loudly, not print bundled rows under the network date", failed)
        assertNull("the snapshot that cannot serve its chunks is dropped", disk.currentKey())
        assertEquals("2026-12-09", store.index().datesFor("train").travelDate)
        assertEquals(1, store.rows("train", "train-01.json").size)
    }

    @Test fun aChunkThatIsNotThePublishedBatchIsRefusedAndRolledBack() {
        // The published index says 2026-12-19 but the train chunk still carries the previous day: a crossed publish.
        val http = publishedFiles(trainChunk = trainRows("2026-12-09"))
        val store = store(http)
        assertTrue(store.refresh()) // the probe is the one-row bus chunk, which is correct
        var failed = false
        try {
            store.rows("train", "train-01.json")
        } catch (e: IllegalStateException) {
            failed = true
        }
        assertTrue(failed)
        assertNull(disk.currentKey())
        assertTrue("a batch that failed its own check is never adopted again", disk.rejectedKeys().isNotEmpty())
        assertFalse("the same index must not reinstall", store.refresh(force = true))
        assertEquals("2026-12-09", store.index().datesFor("train").travelDate)
    }

    @Test fun anIndexWhoseTotalsDisagreeIsNeverInstalled() {
        val broken = published.replace("\"total\": 1", "\"total\": 9")
        assertTrue(broken != published)
        val store = store(publishedFiles(indexText = broken))
        assertFalse(store.refresh())
        assertNull(disk.currentKey())
        assertEquals("2026-12-09", store.index().datesFor("bus").travelDate)
    }

    @Test fun aBodyThatIsNotAnIndexIsNeverInstalled() {
        val store = store(publishedFiles(indexText = "<html>404</html>"))
        assertFalse(store.refresh())
        assertNull(disk.currentKey())
    }

    @Test fun theRefreshIsThrottledAndAQuietCheckAsksOnce() {
        var now = 1_000L
        val http = publishedFiles()
        val store = store(http, clock = { now })
        assertTrue(store.refresh())
        val after = http.requests
        assertFalse("a second refresh inside the interval does nothing", store.refresh())
        assertEquals(after, http.requests)
        now += TransportPriceStore.REFRESH_INTERVAL_MS + 1
        store.refresh()
        assertTrue(http.requests > after)
    }

    @Test fun anOfflineRefreshLeavesTheInstalledSnapshotAlone() {
        val http = publishedFiles()
        val store = store(http)
        assertTrue(store.refresh())
        val key = disk.currentKey()
        http.files.clear()
        assertFalse(store.refresh(force = true))
        assertEquals("no answer is not a reason to drop what is installed", key, disk.currentKey())
    }
}
