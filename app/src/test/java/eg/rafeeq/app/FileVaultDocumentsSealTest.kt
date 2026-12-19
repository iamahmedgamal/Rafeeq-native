package eg.rafeeq.app

import eg.rafeeq.app.storage.seal.LocalSeal
import eg.rafeeq.app.vault.FileVaultDocuments
import eg.rafeeq.app.vault.VaultDocumentsUnreadableException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The vault's document file under the device seal: the vault PIN still seals the documents themselves,
 * this hides the rest of the file (ids, dates, how many documents there are) and puts it under the same
 * key as the app's other local data.
 */
class FileVaultDocumentsSealTest {

    private val seal = LocalSeal(LocalSeal.randomKey())
    private fun f() = File.createTempFile("vault", ".json").also { it.delete() }

    @Test fun theFileOnDiskHoldsNoIdsAndTheListStillReads() {
        val file = f()
        FileVaultDocuments(file, seal).apply {
            put(mapOf("id" to "doc-1", "title" to "جواز", "createdAt" to 1.0))
            put(mapOf("id" to "doc-2", "createdAt" to 2.0))
        }

        val onDisk = String(file.readBytes(), Charsets.ISO_8859_1)
        assertFalse("an id must not be readable in the file", onDisk.contains("doc-1"))
        assertTrue("the file carries the seal's magic", seal.isSealedBytes(file.readBytes()))

        val rows = FileVaultDocuments(file, seal).list()
        assertEquals(listOf("doc-2", "doc-1"), rows.map { it["id"] })
        assertEquals("جواز", rows[1]["title"])
    }

    @Test fun aFileWrittenBeforeTheSealStillOpens() {
        val file = f()
        FileVaultDocuments(file).put(mapOf("id" to "old", "createdAt" to 1.0))

        val rows = FileVaultDocuments(file, seal).list()
        assertEquals(listOf("old"), rows.map { it["id"] })
    }

    @Test fun aFileSealedWithAnotherKeyIsUnreadableAndIsNeverOverwritten() {
        val file = f()
        FileVaultDocuments(file, seal).put(mapOf("id" to "a", "createdAt" to 1.0))
        val before = file.readBytes()

        val other = FileVaultDocuments(file, LocalSeal(LocalSeal.randomKey()))
        assertThrows(VaultDocumentsUnreadableException::class.java) { other.list() }
        assertThrows(VaultDocumentsUnreadableException::class.java) { other.put(mapOf("id" to "z")) }
        assertThrows(VaultDocumentsUnreadableException::class.java) { other.clear() }
        assertArrayEquals("the unreadable file must survive every refused mutation", before, file.readBytes())
    }

    @Test fun clearStillDeletesAReadableSealedFile() {
        val file = f()
        val docs = FileVaultDocuments(file, seal)
        docs.put(mapOf("id" to "a", "createdAt" to 1.0))
        docs.clear()
        assertTrue(docs.list().isEmpty())
        assertFalse(file.exists())
    }
}
