package eg.rafeeq.app.sync

import eg.rafeeq.app.expenses.Json
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.storage.HomeOrderStore
import kotlinx.coroutines.delay
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The nine ways the sync engine could lose an edit, stall a device or burn the Firestore quota, each pinned by a test
 * that fails on the code as it was on `fix/claude-pass`:
 *
 * 1. a key with no stamp took the document's localUpdatedAt as its time, so a stale local value beat a newer edit from
 *    the other phone (and was reported as a conflict that never happened);
 * 2. the first-sync rule ("the device in hand wins") was not applied, so an install-over-update uploaded the account's
 *    values over the person's own;
 * 3. the local snapshot was taken before the network read, and the apply path then wrote it over an edit made during
 *    the download;
 * 4. a failed index read looked exactly like "this account has no index", and the pass wrote the account's index lower;
 * 5. the debounce and merge-path uploads never reached the index, so the other phone skipped the change;
 * 6. the stored hash was the merged payload's (with sidecars) but it was compared against the plain local payload's, so
 *    a mergeable document was re-read and re-written on every pass;
 * 7. a row merge is a union, so a deleted row came back for any id-array key without a tombstone sidecar;
 * 8. a non-mergeable document's envelope was stamped with its upload time, so an older edit uploaded late beat a newer
 *    one;
 * 9. an oversized local payload returned before applying anything, so a person at the size limit never received another
 *    change.
 *
 * The money document is used rather than settings on purpose: applying a settings download hops to the Android main
 * dispatcher, which a plain unit test does not have, and what is under test here is the engine, not that hop.
 */
class SyncEngineFixesTest {

    private class Store : KeyValueStore {
        val values = LinkedHashMap<String, String>()
        override fun get(key: String): String? = values[key]
        override fun set(key: String, value: String) { values[key] = value }
        override fun remove(key: String) { values.remove(key) }
        override fun keys(): Set<String> = values.keys.toSet()
    }

    private class FakeBackend(
        var stored: SyncEnvelope? = null,
        var metaStamps: Map<String, Long>? = null,
        /** Runs inside the network read, the way a person can type while a download is in flight. */
        var duringDownload: (() -> Unit)? = null,
        var failMeta: Boolean = false,
        var docUnderTest: String = SyncDocs.EXPENSES
    ) : SyncBackend {
        var writes = 0
        var downloads = 0
        var metaWrites = 0
        var lastEnvelope: SyncEnvelope? = null
        override val available: Boolean = true
        override var currentUid: String? = "uid-1"
        var duringUpload: (() -> Unit)? = null
        override suspend fun download(docId: String, expectedUid: String): SyncEnvelope? {
            // Only the document under test exists on the account: a fake that answered every id with the same
            // document would be testing a shape the real backend never returns.
            if (docId != docUnderTest) return null
            downloads += 1
            duringDownload?.invoke()
            duringDownload = null
            return stored
        }
        override suspend fun upload(docId: String, envelope: SyncEnvelope, expectedUid: String): Boolean {
            writes += 1
            stored = envelope
            lastEnvelope = envelope
            duringUpload?.invoke()
            duringUpload = null
            return true
        }
        override suspend fun meta(expectedUid: String): Map<String, Long>? {
            if (failMeta) throw IllegalStateException("offline")
            return metaStamps
        }
        override suspend fun writeMeta(stamps: Map<String, Long>, expectedUid: String): Boolean {
            metaWrites += 1
            metaStamps = stamps
            return true
        }
    }

    private fun keysPayload(vararg pairs: Pair<String, String>): String =
        Json.write(linkedMapOf("keys" to linkedMapOf(*pairs)))

    private fun keysOf(payload: String?): Map<String, String> {
        val root = Json.asObject(Json.parse(payload ?: "null")) ?: return emptyMap()
        val keys = Json.asObject(root["keys"]) ?: return emptyMap()
        return keys.mapValues { Json.string(it.value) ?: "" }
    }

    private val clockAt = 9_000L

    private fun engine(store: KeyValueStore, backend: FakeBackend, debounceMs: Long = 5_000L) =
        SyncEngine(
            store = store,
            backend = backend,
            vaultDocs = null,
            clock = { clockAt },
            silenced = { it() },
            debounceMs = debounceMs,
        )

    // 1 --------------------------------------------------------------------------------------------------------
    @Test
    fun `a key with no stamp does not take the time of an unrelated edit`() = runBlocking {
        val store = Store()
        store.set(LIMIT, "local-old")
        store.set(CATEGORIES, "3")
        SyncMeta.update(store, SyncDocs.EXPENSES) {
            it.copy(
                firstSyncDone = true,
                lastDownloadedAt = 1_000L,
                localUpdatedAt = 5_000L, // the person edited the categories at 5000; the limit was not touched
                keyTimes = mapOf(CATEGORIES to 5_000L),
            )
        }
        // The other phone edited the limit at 4000: newer than the last point both sides agreed on, older than the
        // unrelated local edit.
        val backend = FakeBackend(
            stored = SyncEnvelope(updatedAt = 4_000L, payload = keysPayload(LIMIT to "remote-new")),
            metaStamps = mapOf(SyncDocs.EXPENSES to 4_000L),
        )

        engine(store, backend).syncNow()

        assertEquals("the newer edit from the other phone survives", "remote-new", store.get(LIMIT))
        assertEquals("and the local key this phone owns is untouched", "3", store.get(CATEGORIES))
    }

    // 2 --------------------------------------------------------------------------------------------------------
    @Test
    fun `the first sync of a document gives an unstamped key to the account`() = runBlocking {
        val store = Store()
        store.set(LIMIT, "mine")
        // No meta at all: a new phone or an install-over-update. Neither side has a stamp for this key, and "now"
        // made this device win every key the app itself wrote before the first sync (onboarding choices, toggles, a
        // chosen city) and upload it over the account's value - REGRESSION 3 of the 22 Dec review. Without a stamp
        // the account keeps what it has; the test below proves the key the user actually edited still wins.
        val backend = FakeBackend(
            stored = SyncEnvelope(updatedAt = 8_000L, payload = keysPayload(LIMIT to "theirs")),
            metaStamps = mapOf(SyncDocs.EXPENSES to 8_000L),
        )

        engine(store, backend).syncNow()

        assertEquals("the account keeps the key it has", "theirs", store.get(LIMIT))
    }

    @Test
    fun `a stamped key this phone edited still wins the first sync`() = runBlocking {
        val store = Store()
        store.set(LIMIT, "mine")
        // The user edited this key here: it carries its own stamp, newer than the account's copy. Losing it would be
        // the opposite failure - the account overwriting what the person actually typed.
        SyncMeta.update(store, SyncDocs.EXPENSES) { it.copy(keyTimes = mapOf(LIMIT to 9_000L)) }
        val backend = FakeBackend(
            stored = SyncEnvelope(updatedAt = 8_000L, payload = keysPayload(LIMIT to "theirs")),
            metaStamps = mapOf(SyncDocs.EXPENSES to 8_000L),
        )

        engine(store, backend).syncNow()

        assertEquals("the edit made on this phone is the one that survives", "mine", store.get(LIMIT))
    }

    // 3 --------------------------------------------------------------------------------------------------------
    @Test
    fun `an edit made while the download is in flight is not overwritten`() = runBlocking {
        val store = Store()
        store.set(LIMIT, "before")
        val syncing = SyncingKeyValueStore(store)
        SyncMeta.update(store, SyncDocs.EXPENSES) {
            it.copy(firstSyncDone = true, lastDownloadedAt = 1_000L, localUpdatedAt = 1_000L)
        }
        val backend = FakeBackend(
            stored = SyncEnvelope(updatedAt = 2_000L, payload = keysPayload(LIMIT to "remote", CATEGORIES to "1")),
            metaStamps = mapOf(SyncDocs.EXPENSES to 2_000L),
        )
        val engine = engine(syncing, backend)
        syncing.onDirty = { doc, key, deleted -> engine.noteLocalChange(doc, key, deleted) }
        backend.duringDownload = { syncing.set(LIMIT, "typed-during-download") }

        engine.syncNow()

        assertEquals("the edit made during the read survives the apply", "typed-during-download", store.get(LIMIT))
    }

    @Test
    fun `a download from a former account must not mutate the new account store`() = runBlocking {
        val store = Store()
        val backend = FakeBackend(
            stored = SyncEnvelope(updatedAt = 2_000L, payload = keysPayload(LIMIT to "old-account")),
        )
        backend.duringDownload = {
            backend.currentUid = "uid-2"
            SyncOwner.bind(store, "uid-2")
            store.set(LIMIT, "new-account")
        }
        val report = engine(store, backend).syncNow()
        assertEquals(SyncAction.UNAVAILABLE, report.outcomes[SyncDocs.EXPENSES])
        assertEquals("new-account", store.get(LIMIT))
        assertEquals("uid-2", store.get(SyncOwner.OWNER_KEY))
        assertEquals(0, backend.writes)
        assertEquals(0, backend.metaWrites)
    }

    @Test
    fun `a successful late upload must not mark the new account synced`() = runBlocking {
        val store = Store()
        store.set(LIMIT, "old-account")
        val backend = FakeBackend()
        backend.duringUpload = {
            backend.currentUid = "uid-2"
            SyncOwner.bind(store, "uid-2")
            store.set(LIMIT, "new-account")
            SyncMeta.update(store, SyncDocs.EXPENSES) { it.copy(lastUploadedHash = "new-owner-hash") }
        }
        val report = engine(store, backend).syncNow()
        assertEquals(SyncAction.UNAVAILABLE, report.outcomes[SyncDocs.EXPENSES])
        assertEquals("new-account", store.get(LIMIT))
        assertEquals("new-owner-hash", SyncMeta.load(store)[SyncDocs.EXPENSES]?.lastUploadedHash)
        assertEquals(0, backend.metaWrites)
    }

    @Test
    fun `cancellation during a download is not a successful sync`() = runBlocking {
        val store = Store()
        store.set(LIMIT, "local")
        val backend = FakeBackend(duringDownload = { throw CancellationException("test cancellation") })
        var cancelled = false
        try { engine(store, backend).syncNow() } catch (_: CancellationException) { cancelled = true }
        assertTrue(cancelled)
        assertEquals("local", store.get(LIMIT))
        assertEquals(0, backend.writes)
    }

    // 4 --------------------------------------------------------------------------------------------------------
    @Test
    fun `an index that could not be read is not replaced with lower stamps`() = runBlocking {
        val store = Store()
        store.set(LIMIT, "mine")
        SyncMeta.update(store, SyncDocs.EXPENSES) {
            it.copy(firstSyncDone = true, lastDownloadedAt = 500L, localUpdatedAt = 500L, lastUploadedHash = "h")
        }
        // The account holds a much newer document and no index could be read. The real backend answers null here for
        // both "no index" and "the read failed", so the pass must not write a stamp it did not verify.
        val backend = FakeBackend(
            stored = SyncEnvelope(updatedAt = 8_000L, payload = keysPayload(LIMIT to "mine")),
            metaStamps = null,
        )

        engine(store, backend).syncNow()

        val written = backend.metaStamps?.get(SyncDocs.EXPENSES)
        assertNotNull("the index was written", written)
        assertTrue(
            "the index carries the version that was actually read (8000), not the local 500: $written",
            (written ?: 0L) >= 8_000L,
        )
    }

    @Test
    fun `a failed index read leaves the account's index alone`() = runBlocking {
        val store = Store()
        store.set(LIMIT, "mine")
        SyncMeta.update(store, SyncDocs.EXPENSES) {
            it.copy(firstSyncDone = true, lastDownloadedAt = 500L, localUpdatedAt = 500L)
        }
        val backend = FakeBackend(
            stored = SyncEnvelope(updatedAt = 8_000L, payload = keysPayload(LIMIT to "mine")),
            metaStamps = mapOf(SyncDocs.EXPENSES to 8_000L),
            failMeta = true,
        )

        engine(store, backend).syncNow()

        assertEquals("nothing is written over an index that could not be read", 0, backend.metaWrites)
    }

    // 5 --------------------------------------------------------------------------------------------------------
    @Test
    fun `a merge that uploads moves the index with it`() = runBlocking {
        val store = Store()
        store.set(LIMIT, "mine")
        store.set(TRIP_LOG, "[]") // only this phone has it, so the merge has to upload
        SyncMeta.update(store, SyncDocs.EXPENSES) {
            it.copy(firstSyncDone = true, lastDownloadedAt = 1_000L, localUpdatedAt = 2_000L)
        }
        val backend = FakeBackend(
            stored = SyncEnvelope(updatedAt = 1_500L, payload = keysPayload(LIMIT to "theirs")),
            metaStamps = mapOf(SyncDocs.EXPENSES to 1_500L),
        )

        engine(store, backend).syncNow()

        assertEquals("the merge uploaded once", 1, backend.writes)
        assertEquals(
            "the index says the document changed at the upload",
            clockAt,
            backend.metaStamps?.get(SyncDocs.EXPENSES),
        )
    }

    @Test
    fun `an edit that goes out through the five-second timer still moves the index`() = runBlocking {
        val store = Store()
        val syncing = SyncingKeyValueStore(store)
        val backend = FakeBackend(metaStamps = mapOf(SyncDocs.EXPENSES to 1_000L))
        val engine = engine(syncing, backend, debounceMs = 10L)
        syncing.onDirty = { doc, key, deleted -> engine.noteLocalChange(doc, key, deleted) }

        syncing.set(LIMIT, "typed")
        var waited = 0L
        while (backend.writes == 0 && waited < 5_000L) {
            delay(20)
            waited += 20
        }

        assertEquals("the debounced upload landed", 1, backend.writes)
        assertEquals(
            "and the index moved with it, so the other phone sees it",
            clockAt,
            backend.metaStamps?.get(SyncDocs.EXPENSES),
        )
        engine.stop()
    }

    // 6 --------------------------------------------------------------------------------------------------------
    @Test
    fun `a mergeable document is not re-uploaded on the next pass`() = runBlocking {
        val store = Store()
        store.set(LIMIT, "mine")
        SyncMeta.update(store, SyncDocs.EXPENSES) {
            it.copy(firstSyncDone = true, lastDownloadedAt = 1_000L, localUpdatedAt = 1_000L)
        }
        // The account holds a newer limit and nothing else: the merge changes the local side only, so this pass does
        // not upload - and the hash it stores has to be the one the next pass will compute.
        val backend = FakeBackend(
            stored = SyncEnvelope(updatedAt = 1_500L, payload = keysPayload(LIMIT to "theirs")),
            metaStamps = mapOf(SyncDocs.EXPENSES to 1_500L),
        )
        val engine = engine(store, backend)

        engine.syncNow()
        val writesAfterFirst = backend.writes
        engine.syncNow()

        assertEquals("the first pass had nothing to upload", 0, writesAfterFirst)
        assertEquals("and the second pass does not upload a document nobody changed", 0, backend.writes)
    }

    // 7 --------------------------------------------------------------------------------------------------------
    @Test
    fun `a deleted row does not come back for a key with no tombstone sidecar`() {
        val trips = "rfq_metro_saved"
        val local = Json.write(
            linkedMapOf<String, Any?>(
                "keys" to linkedMapOf(trips to "[]"), // the row was deleted here at 3000
                "keyTimes" to linkedMapOf<String, Any?>(trips to 3_000L),
            )
        )
        val remote = Json.write(
            linkedMapOf<String, Any?>(
                "keys" to linkedMapOf(trips to "[{\"id\":\"t1\",\"name\":\"Metro\"}]"),
            )
        )

        val merged = SyncMerge.merge(SyncDocs.TRIPS, local, 3_000L, remote, 1_000L, 1_000L)

        assertNotNull(merged)
        assertEquals("the deletion is not unioned back", "[]", keysOf(merged!!.payload)[trips])
    }

    @Test
    fun `a deleted expense row is still stripped by its tombstone`() {
        val row = "rfq_expenses_v1"
        val deleted = "rfq_expenses_deleted_v1"
        val local = Json.write(
            linkedMapOf<String, Any?>(
                "keys" to linkedMapOf(
                    row to "[{\"id\":\"a\",\"amount\":10,\"updatedAt\":3000}]",
                    deleted to "[{\"id\":\"b\",\"deletedAt\":4000}]",
                ),
            )
        )
        val remote = Json.write(
            linkedMapOf<String, Any?>(
                "keys" to linkedMapOf(
                    row to "[{\"id\":\"a\",\"amount\":10,\"updatedAt\":3000},{\"id\":\"b\",\"amount\":5,\"updatedAt\":1000}]",
                ),
            )
        )

        val merged = SyncMerge.merge(SyncDocs.EXPENSES, local, 3_000L, remote, 1_000L, 1_000L)

        assertNotNull(merged)
        val rows = keysOf(merged!!.payload)[row] ?: ""
        assertTrue("row a stays", rows.contains("\"a\""))
        assertFalse("the tombstoned row b is stripped", rows.contains("\"b\""))
    }

    // 8 --------------------------------------------------------------------------------------------------------
    @Test
    fun `a document that does not merge per key carries its edit time, not its upload time`() = runBlocking {
        val store = Store()
        store.set("rfq_home_order", "[\"a\",\"b\"]")
        SyncMeta.update(store, SyncDocs.HOME_ORDER) {
            it.copy(firstSyncDone = true, lastDownloadedAt = 1_000L, localUpdatedAt = 5_000L)
        }
        // The other phone edited at 4000 and uploaded late; this phone edited at 5000 and syncs now (clock 9000).
        val backend = FakeBackend(
            stored = SyncEnvelope(updatedAt = 4_000L, payload = "{\"order\":[\"z\"]}"),
            metaStamps = mapOf(SyncDocs.HOME_ORDER to 4_000L),
            docUnderTest = SyncDocs.HOME_ORDER,
        )

        engine(store, backend).syncNow()

        assertEquals("the envelope says when the edit happened", 5_000L, backend.lastEnvelope?.updatedAt)
        assertEquals(
            "and this phone still considers itself edited at 5000, so a later edit from the other phone wins",
            5_000L,
            SyncMeta.load(store)[SyncDocs.HOME_ORDER]?.localUpdatedAt,
        )
    }

    // 9 --------------------------------------------------------------------------------------------------------
    @Test
    fun `a document too large to upload still receives a newer one`() = runBlocking {
        val store = Store()
        store.set(LIMIT, "x".repeat(SyncDocs.MAX_PAYLOAD_CHARS + 10))
        SyncMeta.update(store, SyncDocs.EXPENSES) { it.copy(lastDownloadedAt = 1_000L, firstSyncDone = true) }
        val backend = FakeBackend(
            stored = SyncEnvelope(updatedAt = 5_000L, payload = keysPayload(LIMIT to "small")),
            metaStamps = mapOf(SyncDocs.EXPENSES to 5_000L),
        )

        val report = engine(store, backend).syncNow()

        assertEquals(SyncAction.DOWNLOADED, report.outcomes[SyncDocs.EXPENSES])
        assertEquals("small", store.get(LIMIT))
        assertFalse("the document is no longer flagged as stuck", SyncMeta.load(store)[SyncDocs.EXPENSES]?.tooLarge ?: false)
    }

    // 9b - the same branch, with an edit on this phone the account does not have (review, 22 Dec) ---------------
    @Test
    fun `a document too large to upload keeps the edit this phone made`() = runBlocking {
        val store = Store()
        // Over the limit, but a key/value payload: the merge path applies to it.
        val big = "y".repeat(SyncDocs.MAX_PAYLOAD_CHARS + 10)
        store.set(LIMIT, big)
        SyncMeta.update(store, SyncDocs.EXPENSES) {
            it.copy(
                lastDownloadedAt = 1_000L,
                firstSyncDone = true,
                // The edit the user made on this phone, newer than the account's copy.
                keyTimes = mapOf(LIMIT to 9_000L),
            )
        }
        val backend = FakeBackend(
            stored = SyncEnvelope(
                updatedAt = 5_000L,
                payload = keysPayload(LIMIT to "small", CATEGORIES to "[]"),
            ),
            metaStamps = mapOf(SyncDocs.EXPENSES to 5_000L),
        )

        val report = engine(store, backend).syncNow()

        assertEquals(SyncAction.SKIPPED_TOO_LARGE, report.outcomes[SyncDocs.EXPENSES])
        assertTrue("the size warning remains until a safe upload", SyncMeta.load(store)[SyncDocs.EXPENSES]?.tooLarge == true)
        assertEquals("the edit made on this phone survives the download", big, store.get(LIMIT))
        assertEquals("and the account's other key still arrives", "[]", store.get(CATEGORIES))
        assertEquals("nothing is uploaded from the over-limit branch", 0, backend.writes)
    }

    @Test
    fun `an oversized chat list is never replaced by another device's newer list`() = runBlocking {
        val store = Store()
        val mine = "[{\"id\":\"mine\",\"updatedAt\":5,\"content\":\"" + "x".repeat(SyncDocs.MAX_PAYLOAD_BYTES + 10) + "\"}]"
        val theirs = "[{\"id\":\"theirs\",\"updatedAt\":6}]"
        store.set("rfq_ai_chats_v1", mine)
        SyncMeta.update(store, SyncDocs.CHATS) { it.copy(lastDownloadedAt = 1_000L, firstSyncDone = true) }
        val backend = FakeBackend(
            stored = SyncEnvelope(updatedAt = 5_000L, payload = theirs),
            metaStamps = mapOf(SyncDocs.CHATS to 5_000L),
            docUnderTest = SyncDocs.CHATS,
        )
        val report = engine(store, backend).syncNow()
        assertEquals(SyncAction.SKIPPED_TOO_LARGE, report.outcomes[SyncDocs.CHATS])
        assertEquals(mine, store.get("rfq_ai_chats_v1"))
        assertEquals(0, backend.writes)
    }

    private companion object {
        const val LIMIT = "rfq_monthly_budget_limit"
        const val CATEGORIES = "rfq_budget_categories"
        const val TRIP_LOG = "rfq_trip_logs"
    }

    @Test fun homeOrderSurvivesRestoreResetAndAnotherInstall() = runBlocking {
        val backend = FakeBackend(docUnderTest = SyncDocs.HOME_ORDER)
        val phone = Store()
        val order = listOf("trains", "schools", "services")
        HomeOrderStore.choose(phone, order)
        engine(phone, backend).syncNow()
        val fresh = Store()
        val restored = engine(fresh, backend)
        val revision = HomeOrderStore.revision.value
        restored.syncNow()
        assertTrue(HomeOrderStore.revision.value > revision)
        assertEquals(order, HomeOrderStore.visible(fresh))
        val writes = backend.writes
        restored.syncNow()
        assertEquals(writes, backend.writes)
        HomeOrderStore.choose(fresh, null)
        SyncMeta.update(fresh, SyncDocs.HOME_ORDER) { it.copy(localUpdatedAt = 12_000L) }
        restored.syncNow()
        assertEquals("""{"order":[]}""", backend.stored?.payload)
        val reinstall = Store()
        engine(reinstall, backend).syncNow()
        assertEquals("[]", reinstall.get(HomeOrderStore.KEY))
        assertEquals(null, HomeOrderStore.visible(reinstall))
    }

    @Test fun accountOrderBeatsStaleInstallWithoutEcho() = runBlocking {
        val phone = Store()
        HomeOrderStore.choose(phone, listOf("a","b"))
        val backend = FakeBackend(docUnderTest = SyncDocs.HOME_ORDER,
            stored = SyncEnvelope(updatedAt = 8_000L, payload = """{"order":["b","a"]}"""))
        val sync = engine(phone, backend)
        sync.syncNow()
        assertEquals(listOf("b","a"), HomeOrderStore.visible(phone))
        assertEquals(0, backend.writes)
        HomeOrderStore.choose(phone, listOf("a","b"))
        SyncMeta.update(phone, SyncDocs.HOME_ORDER) { it.copy(localUpdatedAt = 10_000L) }
        sync.syncNow()
        assertEquals("""{"order":["a","b"]}""", backend.lastEnvelope?.payload)
    }

    @Test fun switchingHomeOwnerDoesNotQueuePreviousLayout() {
        val store = SyncingKeyValueStore(Store())
        SyncOwner.bind(store, "first")
        HomeOrderStore.choose(store, listOf("a","b"))
        var dirty = 0
        store.onDirty = { _, _, _ -> dirty++ }
        SyncOwner.bind(store, "first")
        assertEquals(listOf("a","b"), HomeOrderStore.visible(store))
        SyncOwner.bind(store, "second")
        assertEquals(null, store.get(HomeOrderStore.KEY))
        assertEquals(0, dirty)
    }
}
