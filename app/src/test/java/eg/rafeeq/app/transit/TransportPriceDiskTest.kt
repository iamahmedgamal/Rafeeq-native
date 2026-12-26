package eg.rafeeq.app.transit

import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * The on-disk snapshot store: the pointer that names the live snapshot, the rollback that goes back to the last
 * good one, and the refusal that keeps a batch this device already found broken from coming back.
 *
 * Pure `java.io` against a temp directory, the same way the data packs' atomic-rename test is.
 */
class TransportPriceDiskTest {

    private lateinit var root: File
    private lateinit var disk: TransportPriceDisk

    private val first = """{"meta":{"sets":{}},"trains":{"origins":[]},"buses":{"dates":[],"origins":[]}}"""
    private val second = """{"meta":{"sets":{}},"trains":{"origins":[]},"buses":{"dates":[],"origins":[]}}  """

    @Before fun setUp() {
        root = Files.createTempDirectory("transportPrices").toFile()
        disk = TransportPriceDisk(root)
    }

    @After fun tearDown() {
        root.deleteRecursively()
    }

    @Test fun anInstalledSnapshotIsTheLiveOne() {
        val key = TransportPriceBatch.key(first)
        assertTrue(disk.install(key, first))
        assertEquals(key, disk.currentKey())
        assertEquals(first, disk.indexText(key))
        assertNull("nothing to roll back to yet", disk.previousKey())
    }

    @Test fun theSnapshotItReplacedStaysReadableForRollback() {
        val a = TransportPriceBatch.key(first)
        val b = TransportPriceBatch.key(second)
        assertTrue(disk.install(a, first))
        assertTrue(disk.install(b, second))
        assertEquals(b, disk.currentKey())
        assertEquals(a, disk.previousKey())
        assertEquals("the rollback target must stay on disk", first, disk.indexText(a))
        assertFalse("re-installing the live snapshot changes nothing", disk.install(b, second))
    }

    @Test fun aChunkIsWrittenUnderItsSnapshotAndOnlyUnderItsOwnName() {
        val key = TransportPriceBatch.key(first)
        disk.install(key, first)
        val bytes = """[{"priceTravelDate":"2026-12-19"}]""".toByteArray()
        assertTrue(disk.putChunk(key, "bus", "bus-1219-01.json", bytes))
        assertArrayEquals(bytes, disk.chunk(key, "bus", "bus-1219-01.json"))

        assertFalse(disk.putChunk(key, "bus", "../index.json", bytes))
        assertFalse(disk.putChunk(key, "bus", "bus/other.json", bytes))
        assertFalse(disk.putChunk(key, "metro", "bus-1219-01.json", bytes))
        assertNull(disk.chunk(key, "bus", "../index.json"))
        assertNull(disk.chunk(key, "train", "bus-1219-01.json"))
    }

    @Test fun aRolledBackSnapshotIsGoneAndNeverComesBack() {
        val a = TransportPriceBatch.key(first)
        val b = TransportPriceBatch.key(second)
        disk.install(a, first)
        disk.install(b, second)
        disk.putChunk(b, "bus", "bus-1219-01.json", byteArrayOf(0x5b, 0x5d))

        assertEquals(a, disk.rollback(b))
        assertEquals(a, disk.currentKey())
        assertNull("the refused batch is off the device", disk.chunk(b, "bus", "bus-1219-01.json"))
        assertTrue(disk.isRejected(b))
        assertFalse("a batch this device refused is not adopted again", disk.install(b, second))
    }

    @Test fun rollingBackWithNothingBehindItLeavesTheBundledCopyInCharge() {
        val a = TransportPriceBatch.key(first)
        disk.install(a, first)
        assertNull(disk.rollback(a))
        assertNull(disk.currentKey())
        assertNull(disk.indexText(a))
    }

    @Test fun anIndexThatNoLongerMatchesItsKeyIsNotRead() {
        val key = TransportPriceBatch.key(first)
        disk.install(key, first)
        File(File(root, key), "index.json").writeText(first.replace("buses", "bussez"))
        assertNull("tampered bytes are not this snapshot", disk.indexText(key))
    }

    @Test fun onlyTheLiveSnapshotAndItsRollbackTargetStay() {
        val a = TransportPriceBatch.key(first)
        val b = TransportPriceBatch.key(second)
        val c = TransportPriceBatch.key("""{"third":true}""")
        disk.install(a, first)
        disk.install(b, second)
        disk.install(c, """{"third":true}""")
        assertFalse(File(root, a).exists())
        assertTrue(File(root, b).exists())
        assertTrue(File(root, c).exists())
    }

    @Test fun anInstallWithTheWrongKeyChangesNothing() {
        assertFalse(disk.install("0123456789abcdef", first))
        assertFalse(disk.install("not-a-key", first))
        assertNull(disk.currentKey())
    }

    @Test fun concurrentInstallsCannotLoseEitherNewSnapshot() {
        val workers = Executors.newFixedThreadPool(2)
        try {
            repeat(20) { i ->
                val a = """{"previous":$i}"""
                val b = """{"left":$i}"""
                val c = """{"right":$i}"""
                val keys = setOf(TransportPriceBatch.key(b), TransportPriceBatch.key(c))
                assertTrue(disk.install(TransportPriceBatch.key(a), a))
                val start = CountDownLatch(1)
                val left = workers.submit<Boolean> { start.await(); disk.install(TransportPriceBatch.key(b), b) }
                val right = workers.submit<Boolean> { start.await(); disk.install(TransportPriceBatch.key(c), c) }
                start.countDown()
                assertTrue("left install at $i", left.get(10, TimeUnit.SECONDS))
                assertTrue("right install at $i", right.get(10, TimeUnit.SECONDS))
                assertEquals("both new batches must survive, irrespective of ordering", keys,
                    setOf(disk.currentKey(), disk.previousKey()))
                assertEquals(b, disk.indexText(TransportPriceBatch.key(b)))
                assertEquals(c, disk.indexText(TransportPriceBatch.key(c)))
            }
        } finally {
            workers.shutdownNow()
        }
    }

    @Test fun failedRollbackKeepsLiveAndPreviousUntilPointerCanMove() {
        val a = TransportPriceBatch.key(first)
        val b = TransportPriceBatch.key(second)
        assertTrue(disk.install(a, first))
        assertTrue(disk.install(b, second))
        val obstruction = File(root, "current.tmp")
        assertTrue(obstruction.mkdir())
        try {
            assertEquals("rollback could not move the pointer", b, disk.rollback(b))
            assertEquals(b, disk.currentKey())
            assertEquals(a, disk.previousKey())
            assertEquals(second, disk.indexText(b))
            assertEquals(first, disk.indexText(a))
        } finally {
            obstruction.delete()
        }
        assertEquals(a, disk.rollback(b))
        assertEquals(a, disk.currentKey())
        assertNull(disk.indexText(b))
    }
}
