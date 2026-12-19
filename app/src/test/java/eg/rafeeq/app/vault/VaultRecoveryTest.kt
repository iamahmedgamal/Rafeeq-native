package eg.rafeeq.app.vault

import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.sync.VaultSync
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The one action that drops a vault file the device cannot open.
 *
 * Every automatic path refuses to write over an unreadable vault - that is the promise the seal made. This is
 * the deliberate exception, and these tests keep it narrow: it deletes the documents, it leaves the PIN's lock
 * alone, it clears a leftover restore journal, and it fails honestly when the store cannot delete.
 */
class VaultRecoveryTest {

    private class Docs(private val canDiscard: Boolean = true) : VaultDocuments {
        var rows: MutableList<Map<String, Any?>> = mutableListOf(mapOf("id" to "doc-1", "createdAt" to 1L))
        var discarded = false
        override fun list(): List<Map<String, Any?>> = rows.toList()
        override fun put(doc: Map<String, Any?>) { rows.add(doc) }
        override fun delete(id: String) { rows.removeAll { it["id"] == id } }
        override fun clear() { rows.clear() }
        override fun discardUnreadable(): Boolean {
            if (!canDiscard) return false
            discarded = true
            rows.clear()
            return true
        }
    }

    @Test fun theUnreadableFileGoesAndTheJournalWithIt() {
        val store = MemoryStore()
        store.set(VaultSync.JOURNAL_KEY, """{"v":1,"docs":[]}""")
        val docs = Docs()
        assertEquals(VaultRecovery.Result.Wiped, VaultRecovery.discardUnreadableVault(store, docs))
        assertTrue(docs.discarded)
        assertTrue(docs.list().isEmpty())
        assertNull("a journal left over from a killed restore has nothing to protect any more", store.get(VaultSync.JOURNAL_KEY))
    }

    @Test fun theLockIsNotTouched() {
        val store = MemoryStore()
        val meta = mapOf<String, Any?>("v" to 2, "salt" to "a".repeat(24), "iterations" to 210000)
        val stored = eg.rafeeq.app.expenses.Json.write(meta)
        store.set(VaultCrypto.VAULT_META_KEY, stored)
        VaultRecovery.discardUnreadableVault(store, Docs())
        assertEquals("the PIN's lock is the person's, not the file's", stored, store.get(VaultCrypto.VAULT_META_KEY))
    }

    @Test fun aStoreThatCannotDeleteSaysSo() {
        assertEquals(VaultRecovery.Result.Failed, VaultRecovery.discardUnreadableVault(MemoryStore(), Docs(canDiscard = false)))
    }
}
