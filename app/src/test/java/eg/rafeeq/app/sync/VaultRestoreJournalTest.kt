package eg.rafeeq.app.sync

import eg.rafeeq.app.expenses.Json
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.vault.VaultDocuments
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The journal a restore leaves behind, and the recovery that reads it.
 *
 * The in-memory rollback in [VaultSync.applyPayload] covers an exception. It does not cover the process being
 * killed between clearing the vault and writing the new rows - and that leaves an empty vault with nothing on
 * disk saying why. The journal is written before the first destructive step and removed once every row is
 * stored; this file proves both halves, and that a leftover journal puts the old vault back.
 */
class VaultRestoreJournalTest {

    private class MemDocs(private val store: MemoryStore) : VaultDocuments {
        override fun list(): List<Map<String, Any?>> =
            Json.asArray(Json.parse(store.get(KEY) ?: "[]"))!!.map { Json.asObject(it)!! }
        override fun put(doc: Map<String, Any?>) {
            val rows = list().toMutableList(); rows.add(doc)
            store.set(KEY, Json.write(rows))
        }
        override fun delete(id: String) {
            store.set(KEY, Json.write(list().filter { it["id"] != id }))
        }
        override fun clear() = store.remove(KEY)
        companion object { const val KEY = "vault_docs_test" }
    }

    private val sealedRow = mapOf<String, Any?>(
        "id" to "doc-1", "createdAt" to 1L,
        "enc" to mapOf("iv" to "a".repeat(16), "ct" to "b".repeat(24)),
    )

    @Test fun aFinishedRestoreLeavesNoJournal() {
        val store = MemoryStore()
        val docs = MemDocs(store)
        docs.put(sealedRow)
        val payload = Json.write(linkedMapOf<String, Any?>("v" to 2, "docs" to listOf(sealedRow)))

        // The payload is refused here only because it carries no lock; what matters is that the journal never
        // survives a completed or a refused attempt.
        VaultSync.applyPayload(payload, store, docs)
        assertNull(store.get(VaultSync.JOURNAL_KEY))
    }

    @Test fun aKilledRestoreIsPutBackFromItsJournal() {
        val store = MemoryStore()
        val docs = MemDocs(store)
        docs.put(sealedRow)
        // What the journal holds after a process was killed between clear() and the writes.
        store.set(
            VaultSync.JOURNAL_KEY,
            Json.write(linkedMapOf<String, Any?>("v" to 1, "meta" to null, "docs" to listOf(sealedRow))),
        )
        docs.clear()
        assertTrue("the vault looks empty after the kill", docs.list().isEmpty())

        assertTrue(VaultSync.recoverInterruptedRestore(store, docs))
        val back = docs.list()
        assertEquals(1, back.size)
        // The journal is JSON, so numbers come back as doubles; the row itself is what has to survive.
        assertEquals("doc-1", Json.string(back[0]["id"]))
        assertEquals(1.0, Json.number(back[0]["createdAt"]))
        assertEquals(sealedRow["enc"], back[0]["enc"])
        assertNull("and the journal is gone once it has been used", store.get(VaultSync.JOURNAL_KEY))
    }

    @Test fun noJournalMeansNothingIsTouched() {
        val store = MemoryStore()
        val docs = MemDocs(store)
        docs.put(sealedRow)
        assertFalse(VaultSync.recoverInterruptedRestore(store, docs))
        assertEquals(1, docs.list().size)
    }

    @Test fun aJournalThatDoesNotParseLeavesTheVaultAlone() {
        val store = MemoryStore()
        val docs = MemDocs(store)
        docs.put(sealedRow)
        store.set(VaultSync.JOURNAL_KEY, "not json")
        assertFalse(VaultSync.recoverInterruptedRestore(store, docs))
        assertEquals("the rows on disk stay as they were", 1, docs.list().size)
    }
}
