package eg.rafeeq.app.profile

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking

import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.IOException

class UpdateArtifactFilesTest {
    @get:Rule val folder = TemporaryFolder()

    @Test fun cancelledAttemptCannotDeleteAnotherAttemptsBytes() {
        val target = UpdateArtifactFiles.target(folder.root, 490, "a".repeat(64))
        val first = UpdateArtifactFiles.pending(target)
        val second = UpdateArtifactFiles.pending(target)
        assertNotEquals(first, second)
        try {
            first.writeText("cancelled partial transfer")
            second.writeText("verified second transfer")
            first.delete()
            assertEquals("verified second transfer", second.readText())
            UpdateArtifactFiles.publish(second, target)
            assertEquals("verified second transfer", target.readText())
            assertFalse(second.exists())
        } finally {
            first.delete()
            second.delete()
        }
    }

    @Test fun coroutineCancellationCleansOnlyItsOwnPartialFile() = runBlocking {
        val target = UpdateArtifactFiles.target(folder.root, 490, "a".repeat(64))
        val started = CompletableDeferred<java.io.File>()
        val writer = launch {
            UpdateArtifactFiles.withPending(target) { first ->
                first.writeText("cancelled partial")
                started.complete(first)
                awaitCancellation()
            }
        }
        val first = started.await()
        UpdateArtifactFiles.withPending(target) { second ->
            second.writeText("verified other attempt")
            writer.cancelAndJoin()
            assertTrue(writer.isCancelled)
            assertFalse(first.exists())
            assertEquals("verified other attempt", second.readText())
            UpdateArtifactFiles.publish(second, target)
        }
        assertEquals("verified other attempt", target.readText())
        Unit
    }

    @Test fun distinctReleaseIdentitiesCannotReplaceInstallerFile() {
        val a = UpdateArtifactFiles.target(folder.root, 490, "a".repeat(64))
        val b = UpdateArtifactFiles.target(folder.root, 491, "a".repeat(64))
        val republished = UpdateArtifactFiles.target(folder.root, 490, "b".repeat(64))
        assertNotEquals(a, b)
        assertNotEquals(a, republished)
        a.writeText("original installer file")
        for (next in listOf(b, republished)) {
            val part = UpdateArtifactFiles.pending(next)
            part.writeText("other release")
            UpdateArtifactFiles.publish(part, next)
        }
        assertEquals("original installer file", a.readText())
    }

    @Test fun renameFailureDoesNotCopyIntoDestination() {
        val target = folder.newFolder("occupied")
        val existing = target.resolve("existing.txt").apply { writeText("preserve") }
        val part = UpdateArtifactFiles.pending(target).apply { writeText("verified bytes") }
        try {
            UpdateArtifactFiles.publish(part, target)
            fail("A directory cannot be replaced by the staged APK")
        } catch (_: IOException) {
            assertTrue(target.isDirectory)
            assertEquals("preserve", existing.readText())
            assertTrue(part.exists())
        } finally {
            part.delete()
        }
    }
}
