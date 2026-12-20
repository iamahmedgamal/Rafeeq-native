package eg.rafeeq.app.sync

import eg.rafeeq.app.storage.KeyValueStore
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
        override val available: Boolean = true
        override val currentUid: String = "uid-1"
        override suspend fun download(docId: String, expectedUid: String): SyncEnvelope? {
            downloads += 1
            return documents[docId]
        }
        override suspend fun upload(docId: String, envelope: SyncEnvelope, expectedUid: String): Boolean = true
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

    /** This phone already holds every document as of [at], so nothing on the server is newer than that. */
    private fun storeHoldingEverythingAt(at: Long): MemoryStore {
        val store = MemoryStore()
        for (docId in SyncDocs.ALL) {
            SyncMeta.update(store, docId) {
                it.copy(lastDownloadedAt = at, firstSyncDone = true)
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
    fun anAccountWithNoIndexReadsEveryDocumentOnceAndWritesTheIndex() = runBlocking {
        val backend = CountingBackend(stamps = null)
        val engine = SyncEngine(storeHoldingEverythingAt(1_000L), backend, vaultDocs = null)

        engine.syncNow()

        assertEquals(1, backend.metaReads)
        assertEquals("no index: every document is read once, exactly as before", SyncDocs.ALL.size, backend.downloads)
        // One write for the whole index, not one per document: the index is an envelope like every other document,
        // so a per-document write would cost nine writes and nine rule checks for the same information.
        assertEquals("the index is built in one write so the next pass costs one read", 1, backend.metaWrites)
        assertEquals(SyncDocs.ALL.toSet(), backend.lastStamps?.keys)
    }
}
