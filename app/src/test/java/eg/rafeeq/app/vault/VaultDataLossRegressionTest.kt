package eg.rafeeq.app.vault

import eg.rafeeq.app.expenses.Json
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.sync.VaultSync
import org.junit.Assert.*
import org.junit.Test

class VaultDataLossRegressionTest {
    private val uid = "synthetic-qa"
    private class SimulatedKill : Error()
    private class CrashDocs(private val inner: VaultDocuments) : VaultDocuments by inner {
        var kill = true
        override fun put(doc: Map<String, Any?>) {
            inner.put(doc)
            if (kill) { kill = false; throw SimulatedKill() }
        }
    }
    private class DurableStore(private val inner: MemoryStore = MemoryStore()) : KeyValueStore by inner {
        var failFinal = false
        var failJournal = false
        var journalWrites = 0
        override fun writeDurably(changes: Map<String, String?>): Boolean {
            if (changes[VaultSync.JOURNAL_KEY] != null) {
                journalWrites++
                if (failJournal) return false
            }
            if (failFinal && changes.containsKey(VaultCrypto.VAULT_META_KEY)) {
                failFinal = false
                // Simulate SharedPreferences committing the in-memory map, then reporting disk failure.
                inner.writeDurably(changes)
                return false
            }
            return inner.writeDurably(changes)
        }
    }
    private fun plain(id: String) = linkedMapOf<String, Any?>(
        "id" to id, "createdAt" to 1L, "title" to "Synthetic",
        "front" to "data:image/png;base64,QQ==", "back" to "data:image/png;base64,Qg==",
        "future" to mapOf("label" to "keep", "n" to 2.0)
    )

    @Test fun rekeySurvivesKillAfterFirstNewRow() {
        val store = DurableStore()
        val (oldKey, meta) = VaultCrypto.createVaultMeta("1234")
        val lock = VaultLock(store)
        lock.saveMeta(meta); lock.saveLegacyHash("old-hash"); lock.saveAttempts(4, 99L)
        val wrap = VaultRecoveryFlow.prepare(store, oldKey, VaultRecoveryKey.SOURCE_ACCOUNT, uid)
        val base = MemoryVaultDocuments(listOf(VaultCrypto.sealDoc(oldKey, plain("a")), VaultCrypto.sealDoc(oldKey, plain("b"))))
        val docs = CrashDocs(base)
        val before = Json.parse(Json.write(base.list()))
        try { VaultRecoveryFlow.recover(store, docs, wrap, uid, "5678"); fail("expected process death") }
        catch (_: SimulatedKill) { }
        assertNotNull(store.get(VaultSync.JOURNAL_KEY))
        assertTrue(VaultSync.ready(store, base))
        assertEquals(before, Json.parse(Json.write(base.list())))
        assertEquals(meta, lock.meta())
        assertEquals("old-hash", lock.legacyHash())
        assertEquals(VaultLock.Attempts(4, 99L), lock.attempts())
        assertEquals(wrap, VaultRecoveryFlow.readWrap(store))
        assertNull(store.get(VaultSync.JOURNAL_KEY))
        assertEquals("keep", Json.asObject(VaultCrypto.unsealDoc(oldKey, base.list().first())["future"])?.get("label"))
    }

    @Test fun adoptSurvivesKillBeforeNewMetaAndRestoresEmptyDevice() {
        val store = DurableStore()
        val (oldKey, _) = VaultCrypto.createVaultMeta("1234")
        val wrap = VaultRecoveryFlow.prepare(store, oldKey, VaultRecoveryKey.SOURCE_ACCOUNT, uid)
        val base = MemoryVaultDocuments()
        val backup = mapOf("v" to 2, "docs" to listOf(VaultCrypto.sealDoc(oldKey, plain("a"))))
        try { VaultRecoveryFlow.adoptBackup(store, CrashDocs(base), backup, wrap, uid, "5678"); fail("expected process death") }
        catch (_: SimulatedKill) {}
        assertNotNull(store.get(VaultSync.JOURNAL_KEY))
        assertTrue(VaultSync.ready(store, base))
        assertTrue(base.list().isEmpty())
        assertNull(VaultLock(store).meta())
        assertEquals(wrap, VaultRecoveryFlow.readWrap(store))
        assertEquals(VaultRecoveryFlow.AdoptOutcome.Done(1), VaultRecoveryFlow.adoptBackup(store, base, backup, wrap, uid, "5678"))
        val newKey = VaultCrypto.openVault("5678", VaultLock(store).meta()!!)!!
        assertEquals("data:image/png;base64,QQ==", VaultCrypto.unsealDoc(newKey, base.list().single())["front"])
    }

    @Test fun durableJournalFailureNeverMutatesDocumentsAndFinalCommitFailureRestoresOldState() {
        val store = DurableStore()
        val (oldKey, meta) = VaultCrypto.createVaultMeta("1234")
        VaultLock(store).saveMeta(meta)
        val wrap = VaultRecoveryFlow.prepare(store, oldKey, VaultRecoveryKey.SOURCE_ACCOUNT, uid)
        val docs = MemoryVaultDocuments(listOf(VaultCrypto.sealDoc(oldKey, plain("a"))))
        val before = Json.parse(Json.write(docs.list()))
        store.failJournal = true
        assertTrue(VaultRecoveryFlow.recover(store, docs, wrap, uid, "5678") is VaultRecoveryFlow.Outcome.Refused)
        assertEquals(before, Json.parse(Json.write(docs.list())))
        assertEquals(meta, VaultLock(store).meta())
        store.failJournal = false; store.failFinal = true
        assertTrue(VaultRecoveryFlow.recover(store, docs, wrap, uid, "5678") is VaultRecoveryFlow.Outcome.Refused)
        assertEquals(before, Json.parse(Json.write(docs.list())))
        assertEquals(meta, VaultLock(store).meta())
        assertEquals(wrap, VaultRecoveryFlow.readWrap(store))
        assertNull(store.get(VaultSync.JOURNAL_KEY))
    }

    @Test fun editorRoundTripRetainsFrontBackAndUnknownFieldsInsideCiphertext() {
        val (key, _) = VaultCrypto.createVaultMeta("1234")
        // Construct the encrypted web shape directly, bypassing the old native whitelist.
        val row = plain("a")
        val secret = row.filterKeys { it != "id" && it != "createdAt" }
        val web = mapOf("id" to "a", "createdAt" to 1L, "enc" to VaultCrypto.encryptText(key, Json.write(secret)).toMap())
        val opened = VaultCrypto.unsealDoc(key, web)
        val edited = VaultCrypto.editedDoc(opened, "Identity", "Edited", null, emptyList())
        val sealed = VaultCrypto.sealDoc(key, edited)
        assertEquals(setOf("id", "createdAt", "enc"), sealed.keys)
        val result = VaultCrypto.unsealDoc(key, sealed)
        assertEquals("Edited", result["title"])
        assertEquals(row["front"], result["front"])
        assertEquals(row["back"], result["back"])
        assertEquals(row["future"], result["future"])
        assertEquals("a", result["id"]); assertEquals(1L, result["createdAt"])
        assertEquals(2, VaultCrypto.documentImages(result).size)
        assertFalse("legacy-only row remains legacy-compatible", result.containsKey("images"))
    }

    @Test fun malformedSealedRowCannotSurviveRecoveryAsIfRekeyed() {
        val store = MemoryStore()
        val (key, meta) = VaultCrypto.createVaultMeta("1234")
        VaultLock(store).saveMeta(meta)
        val wrap = VaultRecoveryFlow.prepare(store, key, VaultRecoveryKey.SOURCE_ACCOUNT, uid)
        val bad = plain("bad") + ("enc" to mapOf("ct" to "missing iv"))
        val docs = MemoryVaultDocuments(listOf(bad))
        assertEquals(VaultRecoveryFlow.Outcome.UnreadableDoc("bad"), VaultRecoveryFlow.recover(store, docs, wrap, uid, "5678"))
        assertEquals(meta, VaultLock(store).meta())
        assertEquals(listOf(bad), docs.list())
    }
    @Test fun durableBatchGoesThroughLocalSeal() {
        val raw = MemoryStore()
        val key = javax.crypto.spec.SecretKeySpec(ByteArray(32){7}, "AES")
        val sealed = eg.rafeeq.app.storage.seal.SealedKeyValueStore(raw, eg.rafeeq.app.storage.seal.LocalSeal(key))
        assertTrue(sealed.writeDurably(mapOf(VaultSync.JOURNAL_KEY to "synthetic-private", VaultCrypto.VAULT_META_KEY to "fixture")))
        assertFalse(raw.get(VaultSync.JOURNAL_KEY)!!.contains("synthetic-private"))
        assertEquals("synthetic-private", sealed.get(VaultSync.JOURNAL_KEY))
        assertTrue(sealed.writeDurably(mapOf(VaultSync.JOURNAL_KEY to null)))
        assertNull(sealed.get(VaultSync.JOURNAL_KEY))
        assertEquals("fixture", sealed.get(VaultCrypto.VAULT_META_KEY))
    }
}
