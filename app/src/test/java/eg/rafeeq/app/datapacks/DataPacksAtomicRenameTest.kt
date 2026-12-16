package eg.rafeeq.app.datapacks

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/**
 * The pointer flip must be one atomic rename OVER the old pointer: the old
 * code deleted `current` first, so a failure or crash between the delete
 * and the rename lost the last-good installed version entirely.
 */
class DataPacksAtomicRenameTest {

    private fun tempDir(): File = Files.createTempDirectory("datapacks-atomic").toFile()

    @Test fun renameOverReplacesExistingPointerInOneStep() {
        val dir = tempDir()
        try {
            val pointer = File(dir, "current").apply { writeText("oldhash") }
            val temp = File(dir, "current.tmp").apply { writeText("newhash") }
            assertTrue(DataPacks.renameOver(temp, pointer))
            assertEquals("newhash", pointer.readText())
            assertFalse("temp is consumed by the rename", temp.exists())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun failedRenameLeavesLastGoodPointerUntouched() {
        val dir = tempDir()
        try {
            val pointer = File(dir, "current").apply { writeText("oldhash") }
            val missingTemp = File(dir, "current.tmp") // never written
            assertFalse(DataPacks.renameOver(missingTemp, pointer))
            // The whole point: no delete-first window, last-good survives.
            assertTrue(pointer.exists())
            assertEquals("oldhash", pointer.readText())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun renameOverSameNameDataFileReplacesContent() {
        val dir = tempDir()
        try {
            // Same-hash reinstall: the pointer still names this file while
            // it is being replaced, so it must swap, never vanish.
            val target = File(dir, "abc.json").apply { writeText("""{"v":1}""") }
            val temp = File(dir, "abc.json.tmp").apply { writeText("""{"v":2}""") }
            assertTrue(DataPacks.renameOver(temp, target))
            assertEquals("""{"v":2}""", target.readText())
        } finally {
            dir.deleteRecursively()
        }
    }

    @Test fun crossDirectoryRenameIsRefusedAndTargetSurvives() {
        val dir = tempDir()
        val other = tempDir()
        try {
            val pointer = File(dir, "current").apply { writeText("oldhash") }
            val temp = File(other, "current.tmp").apply { writeText("newhash") }
            // A cross-filesystem move is a copy, not an atomic swap.
            assertFalse(DataPacks.renameOver(temp, pointer))
            assertEquals("oldhash", pointer.readText())
            assertTrue("refused temp is left for the caller's cleanup", temp.exists())
        } finally {
            dir.deleteRecursively()
            other.deleteRecursively()
        }
    }
}
