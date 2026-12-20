package eg.rafeeq.app.sync

import eg.rafeeq.app.storage.KeyValueStore
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The read cost of one sync pass, counted rather than described (main, 20 Dec: the app was spending ~31k of the
 * 50k daily Firestore reads, ~26k of them unattributed, and a pass used to read every sync document whether
 * anything had changed or not).
 *
 * The index document `users/{uid}/sync/meta` says when each document last changed. A pass reads it once and reads
 * only the documents whose stamp is newer than what this phone already has; a stamp that is missing, zero, or
 * unreadable is treated as "unknown" and that document is read.
 */
class SyncReadsTest {

    private class MemoryStore : KeyValueStore {
        private val values = LinkedHashMap<String, String>()
        override fun get(key: String): String? = values[key]
        override fun set(key: String, value: String) { values[key] = value }
        override fun remove(key: String) { values.remove(key) }
        override fun keys(): Set<String> = values.keys.toSet()
    }

    private class CountingBackend(
        private val stamps: Map<String, Long>?,
        private val documents: Map<String, SyncEnvelope> = emptyMap()
    ) : SyncBackend {
        var metaReads = 0
        var metaWrites = 0
        var downloads = 0
        var lastStamps: Map<String, Long>? = null
        val uploads = LinkedHashMap<String, String>()
        /** Documents whose read throws, which must stop any write to them. */
        var failReads: Set<String> = emptySet()
        override val available: Boolean = true
        override val currentUid: String = "uid-1"
        override suspend fun download(docId: String, expectedUid: String): SyncEnvelope? {
            downloads += 1
            if (docId in failReads) throw IllegalStateException("permission-denied")
            return documents[docId]
        }
        override suspend fun upload(docId: String, envelope: SyncEnvelope, expectedUid: String): Boolean {
            uploads[docId] = envelope.payload
            return true
        }
        override suspend fun meta(expectedUid: String): Map<String, Long>? {
            metaReads += 1
            return stamps
        }
        override suspend fun writeMeta(stamps: Map<String, Long>, expectedUid: String): Boolean {
            metaWrites += 1
            lastStamps = stamps
            return true
        }
    }

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }

    /**
     * This phone has already synced every document as of [at] and has not changed one since: the last uploaded hash
     * matches what it would build now, so a pass has nothing to write.
     */
    private fun storeHoldingEverythingAt(at: Long): MemoryStore {
        val store = MemoryStore()
        for (docId in SyncDocs.ALL) {
            val payload = SyncPayloads.build(docId, store, vaultDocs = null)
            SyncMeta.update(store, docId) {
                it.copy(
                    lastDownloadedAt = at,
                    firstSyncDone = true,
                    lastUploadedHash = payload?.let { text -> sha256(text) }
                )
            }
        }
        return store
    }

    @Test
    fun anIndexThatSaysNothingChangedReadsNoDocument() = runBlocking {
        val at = 1_000L
        val backend = CountingBackend(stamps = SyncDocs.ALL.associateWith { at - 1 })
        val engine = SyncEngine(storeHoldingEverythingAt(at), backend, vaultDocs = null)

        val report = engine.syncNow()

        assertEquals("one read for the index", 1, backend.metaReads)
        assertEquals("no document read when the index says nothing changed", 0, backend.downloads)
        assertEquals("and no index write when nothing moved", 0, backend.metaWrites)
        assertEquals(SyncDocs.ALL.size, report.outcomes.size)
        assertTrue(report.outcomes.values.none { it == SyncAction.DOWNLOADED })
    }

    @Test
    fun onlyTheChangedDocumentIsRead() = runBlocking {
        val at = 1_000L
        val changed = SyncDocs.EXPENSES
        val stamps = SyncDocs.ALL.associateWith { at - 1 }.toMutableMap().apply { put(changed, at + 50) }
        val backend = CountingBackend(
            stamps = stamps,
            documents = mapOf(changed to SyncEnvelope(updatedAt = at + 50, payload = "{\"keys\":{}}"))
        )
        val engine = SyncEngine(storeHoldingEverythingAt(at), backend, vaultDocs = null)

        engine.syncNow()

        assertEquals("index read once", 1, backend.metaReads)
        assertEquals("only the document the index named was read", 1, backend.downloads)
    }

    @Test
    fun anUploadKeepsAKeyOnlyTheAccountHas() = runBlocking {
        // A stale index says nothing changed on the server, but the web has written a key this phone has never seen.
        // Uploading our own payload as-is would delete it without a word, which is the bug this test pins.
        val at = 1_000L
        val store = MemoryStore()
        store.set("rfq_haptic_level", "2")
        SyncMeta.update(store, SyncDocs.SETTINGS) {
            it.copy(lastDownloadedAt = at, firstSyncDone = true, lastUploadedHash = "stale")
        }
        val backend = CountingBackend(
            stamps = SyncDocs.ALL.associateWith { at },
            documents = mapOf(
                SyncDocs.SETTINGS to SyncEnvelope(
                    updatedAt = at,
                    payload = "{\"keys\":{\"papers\":\"[{\\\"id\\\":1}]\"}}"
                )
            )
        )
        val engine = SyncEngine(store, backend, vaultDocs = null)

        engine.syncNow()

        val sent = backend.uploads[SyncDocs.SETTINGS] ?: error("settings was not uploaded")
        assertTrue("the key this phone holds is in the upload", sent.contains("rfq_haptic_level"))
        assertTrue("and so is the key only the account had", sent.contains("papers"))
    }

    @Test
    fun aDocumentThatCannotBeReadIsNotWritten() = runBlocking {
        val at = 1_000L
        val store = MemoryStore()
        store.set("rfq_haptic_level", "2")
        SyncMeta.update(store, SyncDocs.SETTINGS) {
            it.copy(lastDownloadedAt = at, firstSyncDone = true, lastUploadedHash = "stale")
        }
        val backend = CountingBackend(stamps = SyncDocs.ALL.associateWith { at })
        backend.failReads = setOf(SyncDocs.SETTINGS)
        val engine = SyncEngine(store, backend, vaultDocs = null)

        val report = engine.syncNow()

        assertEquals(SyncAction.FAILED, report.outcomes[SyncDocs.SETTINGS])
        assertTrue("nothing was written over a document that could not be read", backend.uploads.isEmpty())
    }

    @Test
    fun anAccountWithNoIndexReadsEveryDocumentOnceAndWritesTheIndex() = runBlocking {
        val backend = CountingBackend(stamps = null)
        val engine = SyncEngine(storeHoldingEverythingAt(1_000L), backend, vaultDocs = null)

        engine.syncNow()

        assertEquals(1, backend.metaReads)
        assertEquals("no index: every document is read once, exactly as before", SyncDocs.ALL.size, backend.downloads)
        // One write for the whole index, not one per document: the index is an envelope like every other document,
        // so a per-document write would cost one write and one rule check per document in SyncDocs.ALL for the same
        // information.
        assertEquals("the index is built in one write so the next pass costs one read", 1, backend.metaWrites)
        assertEquals(SyncDocs.ALL.toSet(), backend.lastStamps?.keys)
    }
}
