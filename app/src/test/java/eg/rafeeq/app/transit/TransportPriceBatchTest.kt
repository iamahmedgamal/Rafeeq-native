package eg.rafeeq.app.transit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The gate the network snapshot has to pass, against the snapshot the app actually ships.
 *
 * Every refusal below is a shape a real publish can produce — a body that is not the snapshot, a set whose total
 * disagrees with its own origins, a day the panel would have to print with nothing behind it, a file name that
 * would walk out of the cache directory — and the rule is that each one ends at the bundled copy instead of a
 * screen.
 */
class TransportPriceBatchTest {

    private fun asset(path: String): File {
        val roots = listOf("src/main/assets/", "app/src/main/assets/")
        return roots.map { File(it + path) }.firstOrNull { it.exists() } ?: error("missing bundled asset $path")
    }

    private fun text(path: String): String =
        asset(path).bufferedReader(Charsets.UTF_8).use { it.readText() }

    private val indexText: String get() = text(TransportPrices.INDEX_ASSET)

    private val index: TransportPrices.Index by lazy { TransportPriceBatch.parseIndex(indexText)!! }

    private fun rows(mode: String, file: String): List<JMap> =
        (MiniJson.parse(text(TransportPrices.chunkAsset(mode, file))) as? List<*>)?.mapNotNull { it as? JMap }
            ?: emptyList()

    /** The shipped multi-set shape, cut down to two origins, for the refusals the real file cannot show. */
    private fun synthetic(
        busTotal: Int = 2,
        busRows: Int = 2,
        trainTravelDate: String = "2026-12-19",
        busSetKey: String = "2026-12-19",
        busSetTravelDate: String = "2026-12-19",
        trainSha: String = "",
        topBusTotal: Int = busTotal,
        trainsTotal: Int = 2,
    ): String = """
        {
          "meta": { "sets": {
            "buses": { "travelDate": "2026-12-19", "fetchedAt": "2026-12-18" },
            "trains": { "travelDate": "$trainTravelDate", "fetchedAt": "2026-12-18" }
          } },
          "trains": { "total": $trainsTotal, "origins": [ { "origin": "ابوتشت", "file": "train-1221-01.json", "rows": 2${if (trainSha.isEmpty()) "" else ", \"sha256\": \"$trainSha\""} } ] },
          "buses": {
            "dates": ["$busSetKey"],
            "total": $topBusTotal,
            "sets": { "$busSetKey": {
              "travelDate": "$busSetTravelDate", "fetchedAt": "2026-12-18",
              "total": $busTotal,
              "origins": [ { "origin": "ابو قرقاص", "file": "bus-1219-01.json", "rows": $busRows } ]
            } }
          }
        }
    """.trimIndent()

    private fun rowsOf(vararg travelDates: String, count: Int = 2): List<JMap> =
        (0 until count).map { i ->
            mapOf<String, Any?>(
                "id" to "row-$i",
                "operator" to "Go Bus",
                "originAr" to "القاهرة",
                "destinationAr" to "الغردقة",
                "priceTravelDate" to travelDates.getOrElse(i) { travelDates.last() },
                "priceFetchedAt" to "2026-12-18",
                "startFrom" to 100.0,
            )
        }

    @Test fun theShippedIndexPassesTheGate() {
        val parsed = TransportPriceBatch.parseIndex(indexText)
        assertNotNull("the snapshot the APK ships must pass the gate it now applies to the network", parsed)
        assertTrue(TransportPriceBatch.dated(parsed!!))
        assertEquals(16, TransportPriceBatch.key(indexText).length)
        assertTrue(TransportPriceBatch.isKey(TransportPriceBatch.key(indexText)))
    }

    @Test fun aBodyThatIsNotTheSnapshotIsRefused() {
        assertNull(TransportPriceBatch.parseIndex(""))
        assertNull(TransportPriceBatch.parseIndex("   "))
        assertNull(TransportPriceBatch.parseIndex("<html><body>الصفحة مش موجودة</body></html>"))
        assertNull(TransportPriceBatch.parseIndex("{\"meta\":{}"))
        assertNull(TransportPriceBatch.parseIndex("{}"))
        // Right JSON, wrong document: no sets, no origins.
        assertNull(TransportPriceBatch.parseIndex("{\"meta\":{\"sets\":{}},\"buses\":{},\"trains\":{}}"))
    }

    @Test fun aSetWhoseTotalDisagreesWithItsOwnOriginsIsRefused() {
        val wrong = TransportPriceBatch.parseIndex(synthetic(busTotal = 5, busRows = 2))
        assertNotNull("shape alone is not the gate", wrong)
        assertFalse("a truncated publish must not be adopted", TransportPriceBatch.dated(wrong!!))

        val right = TransportPriceBatch.parseIndex(synthetic(busTotal = 2, busRows = 2))
        assertTrue(TransportPriceBatch.dated(right!!))
    }

    @Test fun aPublishThatLostAWholeSetIsRefused() {
        assertTrue(TransportPriceBatch.dated(TransportPriceBatch.parseIndex(synthetic())!!))
        val lostBusSet = TransportPriceBatch.parseIndex(synthetic(busTotal = 2, topBusTotal = 9))
        assertFalse("the bus total must be the sets it publishes", TransportPriceBatch.dated(lostBusSet!!))
        val lostTrainRows = TransportPriceBatch.parseIndex(synthetic(trainsTotal = 9))
        assertFalse("the train total must be the rows its origins promise", TransportPriceBatch.dated(lostTrainRows!!))
    }

    @Test fun aSetWhoseKeyAndTravelDateDisagreeIsRefused() {
        val crossed = TransportPriceBatch.parseIndex(
            synthetic(busSetKey = "2026-12-19", busSetTravelDate = "2026-12-18")
        )
        assertFalse(TransportPriceBatch.dated(crossed!!))
    }

    @Test fun anIndexThatCannotDateTheTrainsIsRefused() {
        val undated = TransportPriceBatch.parseIndex(synthetic(trainTravelDate = ""))
        // The parser still builds an index (the bus pair dates the panel); the gate is what refuses to show a
        // trains section with no day on it.
        if (undated != null) assertFalse(TransportPriceBatch.dated(undated))
        val impossible = TransportPriceBatch.parseIndex(synthetic(trainTravelDate = "2026-02-31"))
        if (impossible != null) assertFalse(TransportPriceBatch.dated(impossible))
    }

    @Test fun theShippedChunksAreTheChunksTheirIndexNames() {
        // train-01.json was the 19 December chunk and left the bundle with that day (main, 20 Dec); the flat list the
        // screens read names train-1221-* now, so the shipped chunk under test is that one.
        // The flat list names the day the header describes; asking for a fixed 1221 file went null the morning
        // the header moved to 22 December (21 Dec 2026). The file comes from the index now.
        val trainFile = index.trains.first().file
        val train = TransportPriceBatch.originFor(index, "train", trainFile)
        assertNotNull(train)
        assertTrue(TransportPriceBatch.chunkOk(train!!.second, train.first, rows("train", trainFile)))

        val busFile = index.busSets.first().origins.first().file
        val bus = TransportPriceBatch.originFor(index, "bus", busFile)
        assertNotNull(bus)
        assertTrue(TransportPriceBatch.chunkOk(bus!!.second, bus.first, rows("bus", busFile)))
    }

    @Test fun aChunkThatIsNotTheBatchItsIndexDescribesIsRefused() {
        val trainFile = index.trains.first().file
        val train = TransportPriceBatch.originFor(index, "train", trainFile)!!
        val shipped = rows("train", trainFile)

        // One row short: a truncated download.
        assertFalse(TransportPriceBatch.chunkOk(train.second, train.first, shipped.drop(1)))
        // One row too many: another day's file under this name.
        assertFalse(TransportPriceBatch.chunkOk(train.second, train.first, shipped + shipped.first()))
        // The right count, dated by another travel day: the lie the row-level date line exists to prevent.
        val shifted = shipped.map { it + ("priceTravelDate" to "2026-12-08") }
        assertFalse(TransportPriceBatch.chunkOk(train.second, train.first, shifted))
        // No dates at all: the file cannot prove which day it belongs to.
        val undated = shipped.map { it - "priceTravelDate" }
        assertFalse(TransportPriceBatch.chunkOk(train.second, train.first, undated))
        assertFalse(TransportPriceBatch.chunkOk(train.second, train.first, null))
    }

    @Test fun aFileNameFromAnIndexNeverLeavesTheCacheFolder() {
        assertTrue(TransportPriceBatch.isFileName("bus-1219-01.json"))
        assertTrue(TransportPriceBatch.isFileName("train-01.json"))
        assertFalse(TransportPriceBatch.isFileName("../index.json"))
        assertFalse(TransportPriceBatch.isFileName("bus/../train-01.json"))
        assertFalse(TransportPriceBatch.isFileName("/data/transportPrices/bus/x.json"))
        assertFalse(TransportPriceBatch.isFileName(".hidden.json"))
        assertFalse(TransportPriceBatch.isFileName("bus-01.json?x=1"))
        assertNull(TransportPriceBatch.originFor(index, "train", "../index.json"))
        assertNull(TransportPriceBatch.originFor(index, "train", "train-99.json"))
    }

    @Test fun aChunkThatPublishesADigestMustMatchIt() {
        // The chunk is one this bundle actually carries, not a day frozen in the test: the re-sync of 22 Dec dropped
        // 2026-12-21 because the published index no longer carried it, and the old name pointed at a file that had
        // left the bundle. The rule under test is "a published digest matches its bytes", whichever chunk ships.
        val shipped = index.origins("train").firstOrNull { it.sha256.isNotEmpty() }
            ?: error("no train origin publishes a digest in the bundled index")
        val file = shipped.file
        val bytes = asset(TransportPrices.chunkAsset("train", file)).readBytes()
        val digest = TransportPriceBatch.sha256Hex(bytes)
        val signed = TransportPrices.Origin(shipped.origin, file, shipped.rows, emptyList(), digest)
        assertTrue(TransportPriceBatch.shaOk(signed, bytes))
        assertFalse("one byte more is not the published file", TransportPriceBatch.shaOk(signed, bytes + byteArrayOf(0x20)))
        // A bus origin publishes no digest today: the count and the dates are what decide.
        val unsigned = TransportPrices.Origin("ابو قرقاص", file, 1, emptyList())
        assertTrue(unsigned.sha256.isEmpty())
        assertTrue(TransportPriceBatch.shaOk(unsigned, byteArrayOf(0x5b, 0x5d)))
    }

    @Test fun aDigestInTheIndexIsCarriedAndGated() {
        val digest = "f1dadeca98fef5e127e8f0610b4d82e599584e8424ae7e5182f4256e093b8e04"
        val signed = TransportPriceBatch.parseIndex(synthetic(trainSha = digest))
        assertNotNull(signed)
        assertEquals(digest, TransportPriceBatch.originFor(signed!!, "train", "train-1221-01.json")!!.first.sha256)
        assertTrue(TransportPriceBatch.dated(signed))
        // Not a digest: a published field that is not 64 hex characters is not something to verify against.
        val junk = TransportPriceBatch.parseIndex(synthetic(trainSha = "not-a-digest"))
        assertNotNull(junk)
        assertFalse(TransportPriceBatch.dated(junk!!))
    }

    @Test fun theProbeIsTheSmallestChunkOfTheBatch() {
        val probe = TransportPriceBatch.probeOrigin(index)
        assertNotNull(probe)
        val smallest = (index.trains + index.busSets.flatMap { it.origins }).minOf { it.rows }
        assertEquals(smallest, probe!!.origin.rows)
        assertTrue(TransportPriceBatch.isFileName(probe.origin.file))
    }

    @Test fun thePublishedCompleteVerdictReachesTheReader() {
        // The publisher's own `complete` is carried as it stands (main, 20 Dec). The days are read from the file,
        // never written here: a day leaves the index with its chunks, so naming 20 and 21 December turned this red
        // on that calendar change rather than on a reader that lost the field.
        val raw = MiniJson.parse(indexText) as JMap
        val rawTrainDays = ((raw["meta"] as? JMap)?.get("sets") as? JMap)?.get("trainsByDate") as? JMap
            ?: error("the bundled index publishes no train sets")
        assertTrue("the bundled index publishes at least one train day", rawTrainDays.keys.isNotEmpty())
        for (date in rawTrainDays.keys.map { it.toString() }) {
            assertEquals(
                "$date train flag is the publisher's own",
                (rawTrainDays[date] as? JMap)?.get("complete") as? Boolean,
                index.trainSet(date)?.complete,
            )
        }
        val rawBusSets = (raw["buses"] as? JMap)?.get("sets") as? JMap
            ?: error("the bundled index publishes no bus sets")
        assertTrue("the bundled index carries at least one bus day", index.busDates().isNotEmpty())
        for (date in index.busDates()) {
            assertEquals(
                "$date bus flag is the publisher's own",
                (rawBusSets[date] as? JMap)?.get("complete") as? Boolean,
                index.busSets.firstOrNull { it.date == date }?.complete,
            )
        }
    }

    @Test fun theSnapshotKeyFollowsTheIndexBytes() {
        val a = TransportPriceBatch.key(indexText)
        assertEquals(a, TransportPriceBatch.key(indexText))
        // The anchor is a key the index always carries, not a travel date: this test used to flip "2026-12-09" and
        // that day left the bundle, so the substitution stopped happening and the test failed on data, not on code.
        val changed = indexText.replace("\"buses\"", "\"buses_\"")
        assertTrue(changed != indexText)
        assertTrue(TransportPriceBatch.key(changed) != a)
    }
}
