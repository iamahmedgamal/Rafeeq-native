package eg.rafeeq.app.datapacks

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DataPackManifestTest {

    private fun entry(id: String, version: Int, minApp: Int = 0) = PackEntry(
        id = id,
        version = version,
        sha256 = "a".repeat(64),
        sizeBytes = 100,
        url = "https://rafeeq-eg.pages.dev/data/packs/$id/$version.json",
        minAppVersion = minApp,
    )

    private fun manifest(vararg packs: PackEntry) =
        DataManifest(manifestVersion = 1, generatedAt = "2026-12-11", packs = packs.toList())

    @Test
    fun newerKnownPackDownloads() {
        val updates = DataPackLogic.updatesFor(
            manifest(entry("services", 2)),
            installedVersions = mapOf("services" to 1),
            knownIds = setOf("services"),
            appVersionCode = 451,
        )
        assertEquals(listOf("services"), updates.map { it.id })
    }

    @Test
    fun sameOrOlderVersionKeepsBundled() {
        val updates = DataPackLogic.updatesFor(
            manifest(entry("services", 1), entry("offices", 1)),
            installedVersions = mapOf("services" to 1, "offices" to 3),
            knownIds = setOf("services", "offices"),
            appVersionCode = 451,
        )
        assertTrue(updates.isEmpty())
    }

    @Test
    fun unknownPackAndNewerAppRequirementAreIgnored() {
        val updates = DataPackLogic.updatesFor(
            manifest(entry("mystery", 9), entry("services", 2, minApp = 999)),
            installedVersions = mapOf("services" to 1),
            knownIds = setOf("services"),
            appVersionCode = 451,
        )
        assertTrue(updates.isEmpty())
    }

    @Test
    fun malformedEntriesNeverDownload() {
        val bad = listOf(
            entry("services", 2).copy(sha256 = "short"),
            entry("services", 2).copy(sizeBytes = 0),
            entry("services", 2).copy(url = "http://insecure.example/pack.json"),
        )
        bad.forEach { candidate ->
            assertTrue(
                DataPackLogic.updatesFor(
                    manifest(candidate), mapOf("services" to 1), setOf("services"), 451,
                ).isEmpty()
            )
        }
    }

    @Test
    fun verifyRequiresExactSizeAndHash() {
        val bytes = "hello pack".toByteArray(Charsets.UTF_8)
        val good = entry("services", 2).copy(
            sha256 = DataPackLogic.sha256Hex(bytes),
            sizeBytes = bytes.size.toLong(),
        )
        assertTrue(DataPackLogic.verify(good, bytes))
        assertFalse(DataPackLogic.verify(good, "hello pacK".toByteArray(Charsets.UTF_8)))
        assertFalse(DataPackLogic.verify(good.copy(sizeBytes = 1), bytes))
    }

    @Test
    fun concurrentLaunchAndResumeOnlyOneCheckPassesTheStampGate() = runBlocking {
        val gate = DataPackCheckGate()
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val now = 1_000_000L
        var stamp = 0L
        var fetches = 0
        suspend fun check(): Int = gate.run {
            if (!DataPackLogic.shouldCheck(stamp, now)) return@run 0
            fetches++
            started.complete(Unit)
            release.await()
            stamp = now
            1
        }
        val launch = async { check() }
        started.await()
        val resume = async(start = CoroutineStart.UNDISPATCHED) { check() }
        assertFalse("the second pass cannot read the old stamp", resume.isCompleted)
        release.complete(Unit)
        assertEquals(1, launch.await())
        assertEquals(0, resume.await())
        assertEquals(1, fetches)
    }

    @Test
    fun checkCadenceThrottlesToSixHours() {
        val hour = 60L * 60 * 1000
        assertTrue(DataPackLogic.shouldCheck(0L, 1_000L))
        assertFalse(DataPackLogic.shouldCheck(1_000L, 1_000L + 5 * hour))
        assertTrue(DataPackLogic.shouldCheck(1_000L, 1_000L + 6 * hour))
    }
}
