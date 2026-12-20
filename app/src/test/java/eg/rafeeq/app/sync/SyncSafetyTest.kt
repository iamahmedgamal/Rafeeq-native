package eg.rafeeq.app.sync

import eg.rafeeq.app.storage.KeyValueStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The three ways a sync pass could lose a person's data, each pinned by a test that fails on the old behaviour:
 *
 * 1. An upload merging into a document written by a newer schema, and writing it back in this build's shape.
 * 2. Signing out - which deletes everything on the phone - after a pass that did not finish.
 * 3. A tie in a document that does not merge per key (homeOrder, chats) letting this phone upload its own list over the
 *    other device's.
 */
class SyncSafetyTest {

    private class MemoryStore : KeyValueStore {
        private val values = LinkedHashMap<String, String>()
        override fun get(key: String): String? = values[key]
        override fun set(key: String, value: String) { values[key] = value }
        override fun remove(key: String) { values.remove(key) }
        override fun keys(): Set<String> = values.keys.toSet()
    }

    private class FakeBackend(
        private val stamps: Map<String, Long>?,
        private val documents: Map<String, SyncEnvelope> = emptyMap()
    ) : SyncBackend {
        val uploads = LinkedHashMap<String, String>()
        override val available: Boolean = true
        override val currentUid: String = "uid-1"
        override suspend fun download(docId: String, expectedUid: String): SyncEnvelope? = documents[docId]
        override suspend fun upload(docId: String, envelope: SyncEnvelope, expectedUid: String): Boolean {
            uploads[docId] = envelope.payload
            return true
        }
        override suspend fun meta(expectedUid: String): Map<String, Long>? = stamps
        override suspend fun writeMeta(stamps: Map<String, Long>, expectedUid: String): Boolean = true
    }

    @Test
    fun aDocumentWrittenByANewerSchemaIsNeverWrittenOver() = runBlocking {
        val store = MemoryStore()
        store.set("rfq_haptic_level", "2")
        SyncMeta.update(store, SyncDocs.SETTINGS) {
            it.copy(lastDownloadedAt = 1_000L, firstSyncDone = true, lastUploadedHash = "stale")
        }
        // The account holds a document this build does not understand, and the index says nothing new - so the pass
        // goes straight to writing, which is exactly the path that used to merge into it and write it back.
        val backend = FakeBackend(
            stamps = SyncDocs.ALL.associateWith { 1_000L },
            documents = mapOf(
                SyncDocs.SETTINGS to SyncEnvelope(
                    schemaVersion = 99,
                    updatedAt = 1_000L,
                    payload = "{\"shiny\":{\"new\":\"shape\"}}"
                )
            )
        )
        val report = SyncEngine(store, backend, vaultDocs = null).syncNow()

        assertEquals(SyncAction.FAILED, report.outcomes[SyncDocs.SETTINGS])
        assertTrue("nothing may be written over a document from a newer schema", backend.uploads.isEmpty())
    }

    @Test
    fun signingOutIsRefusedWhenADocumentCouldNotBeWritten() {
        val report = SyncReport(SyncDocs.ALL.associateWith { SyncAction.UP_TO_DATE } + mapOf(SyncDocs.EXPENSES to SyncAction.FAILED))
        assertFalse("a failed document is the only copy, and the wipe would take it", SignOutGate.allowed(report))
    }

    @Test
    fun signingOutIsAllowedWhenThereIsNoSyncLaneAtAll() {
        // A build with no Firebase config: nothing can be uploaded, so refusing would trap the person in the account.
        val report = SyncReport(SyncDocs.ALL.associateWith { SyncAction.UNAVAILABLE })
        assertTrue(SignOutGate.allowed(report))
    }

    @Test
    fun signingOutIsRefusedWhenThePassLostItsIdentity() {
        val report = SyncReport(SyncDocs.ALL.associateWith { SyncAction.UP_TO_DATE } + mapOf(SyncDocs.GOALS to SyncAction.UNAVAILABLE))
        assertFalse(SignOutGate.allowed(report))
        assertFalse("a pass that threw is not a pass that finished", SignOutGate.allowed(null))
    }

    @Test
    fun aTieOnAListDocumentKeepsTheAccountCopy() = runBlocking {
        val store = MemoryStore()
        val mine = "[{\"id\":\"mine\",\"updatedAt\":5}]"
        val theirs = "[{\"id\":\"theirs\",\"updatedAt\":6}]"
        store.set("rfq_ai_chats_v1", mine)
        SyncMeta.update(store, SyncDocs.CHATS) {
            it.copy(localUpdatedAt = 2_000L, lastDownloadedAt = 0L, firstSyncDone = true, lastUploadedHash = "other")
        }
        val backend = FakeBackend(
            stamps = SyncDocs.ALL.associateWith { 2_000L },
            documents = mapOf(SyncDocs.CHATS to SyncEnvelope(updatedAt = 2_000L, payload = theirs))
        )

        val report = SyncEngine(store, backend, vaultDocs = null).syncNow()

        // At an equal timestamp the account wins: the phone must not upload its list over the other device's.
        assertEquals(SyncAction.DOWNLOADED, report.outcomes[SyncDocs.CHATS])
        assertFalse("the phone's list was not uploaded over the account's", backend.uploads.containsKey(SyncDocs.CHATS))
        // The account's conversation landed on the phone, and the phone's own one is gone from that document.
        val stored = store.get("rfq_ai_chats_v1") ?: ""
        assertTrue(stored.contains("theirs"))
        assertFalse(stored.contains("\"mine\""))
    }
}
