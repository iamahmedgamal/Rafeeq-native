package eg.rafeeq.app.sync

import eg.rafeeq.app.expenses.Json
import eg.rafeeq.app.storage.KeyValueStore
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The engine's write path, against the case that loses data in the field: one document, written from two places.
 *
 * A sync document is one Firestore document whose whole content is a single string. A write that is not based on
 * what is already there replaces it, and every key the other side put in it disappears - with no error and no
 * sign. These tests drive the real [SyncEngine] (not a helper) with a fake backend, so what they prove is what
 * the app does.
 */
class SyncEngineMergeWriteTest {

    private class Store : KeyValueStore {
        private val values = LinkedHashMap<String, String>()
        override fun get(key: String): String? = values[key]
        override fun set(key: String, value: String) { values[key] = value }
        override fun remove(key: String) { values.remove(key) }
        override fun keys(): Set<String> = values.keys.toSet()
    }

    private class FakeBackend(var stored: SyncEnvelope? = null, var metaStamps: Map<String, Long>? = null) : SyncBackend {
        var writes = 0
        var failReads = false
        override val available: Boolean = true
        override val currentUid: String = "uid-1"
        override suspend fun download(docId: String, expectedUid: String): SyncEnvelope? {
            if (failReads) throw IllegalStateException("offline")
            return stored
        }
        override suspend fun upload(docId: String, envelope: SyncEnvelope, expectedUid: String): Boolean {
            writes += 1
            stored = envelope
            return true
        }
        override suspend fun meta(expectedUid: String): Map<String, Long>? = metaStamps
        override suspend fun writeMeta(stamps: Map<String, Long>, expectedUid: String): Boolean {
            metaStamps = stamps
            return true
        }
    }

    private fun keys(vararg pairs: Pair<String, String>): String =
        Json.write(linkedMapOf("keys" to linkedMapOf(*pairs)))

    private fun keysOf(payload: String?): Map<String, Any?>? =
        Json.asObject(Json.asObject(Json.parse(payload ?: "null"))?.get("keys"))

    /** A phone that has synced this document before, at [at], and holds [localKeys] now. */
    private fun phoneHolding(at: Long, vararg localKeys: Pair<String, String>): Store {
        val store = Store()
        for ((key, value) in localKeys) store.set(key, value)
        SyncMeta.update(store, SyncDocs.SETTINGS) {
            it.copy(firstSyncDone = true, lastDownloadedAt = at, localUpdatedAt = at + 1_000L, lastUploadedHash = "old")
        }
        return store
    }

    private fun engine(store: Store, backend: FakeBackend) =
        SyncEngine(store = store, backend = backend, vaultDocs = null, clock = { 5_000L }, silenced = { it() })

    @Test
    fun `a key the account holds survives this phone's write`() = runBlocking {
        // The account holds `theme`, written elsewhere. This phone holds `rfq_lang` and has never seen `theme`.
        val backend = FakeBackend(
            stored = SyncEnvelope(updatedAt = 1_000L, payload = keys("theme" to "dark")),
            metaStamps = mapOf(SyncDocs.SETTINGS to 1_000L)
        )
        val store = phoneHolding(1_000L, "rfq_lang" to "en")

        engine(store, backend).syncNow()

        val onServer = keysOf(backend.stored?.payload)
        assertNotNull(onServer)
        assertEquals("the other side's key is still there", "dark", onServer!!["theme"])
        assertEquals("this phone's key landed", "en", onServer["rfq_lang"])
    }

    @Test
    fun `an unreadable account document is not treated as a first write`() = runBlocking {
        val backend = FakeBackend(stored = SyncEnvelope(updatedAt = 1_000L, payload = keys("theme" to "dark")))
        backend.failReads = true
        val store = Store()
        store.set("rfq_lang", "en")
        // No index at all: the pass must read the document, and the read fails.
        SyncMeta.update(store, SyncDocs.SETTINGS) { it.copy(firstSyncDone = true, localUpdatedAt = 9_000L) }

        engine(store, backend).syncNow()

        assertEquals("a failed read writes nothing", 0, backend.writes)
        assertEquals("the account's document is untouched", keys("theme" to "dark"), backend.stored!!.payload)
    }

    @Test
    fun `a new edit does not cancel a batch already uploading`() = runBlocking {
        val values = java.util.concurrent.ConcurrentHashMap<String, String>()
        val local = object : KeyValueStore {
            override fun get(key: String): String? = values[key]
            override fun set(key: String, value: String) { values[key] = value }
            override fun remove(key: String) { values.remove(key) }
            override fun keys(): Set<String> = values.keys.toSet()
        }
        val started = CompletableDeferred<Unit>()
        val release = CompletableDeferred<Unit>()
        val firstFinished = CompletableDeferred<Unit>()
        val second = CompletableDeferred<String>()
        val calls = java.util.concurrent.atomic.AtomicInteger()
        val backend = object : SyncBackend {
            override val available = true
            override val currentUid = "uid-1"
            override suspend fun download(docId: String, expectedUid: String): SyncEnvelope? = null
            override suspend fun upload(docId: String, envelope: SyncEnvelope, expectedUid: String): Boolean {
                if (calls.incrementAndGet() == 1) {
                    started.complete(Unit)
                    release.await()
                    firstFinished.complete(Unit)
                } else {
                    check(firstFinished.isCompleted)
                    second.complete(envelope.payload)
                }
                return true
            }
        }
        val engine = SyncEngine(local, backend, null, debounceMs = 0)
        try {
            local.set("rfq_lang", "en")
            engine.noteLocalChange(SyncDocs.SETTINGS, "rfq_lang")
            withTimeout(5_000L) { started.await() }
            local.set("rfq_lang", "ar")
            engine.noteLocalChange(SyncDocs.SETTINGS, "rfq_lang")
            release.complete(Unit)
            val payload = withTimeout(5_000L) { second.await() }
            assertEquals("ar", keysOf(payload)?.get("rfq_lang"))
            assertEquals(2, calls.get())
        } finally {
            engine.stop()
        }
    }
}
