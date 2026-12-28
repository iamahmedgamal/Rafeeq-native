package eg.rafeeq.app.sync

import eg.rafeeq.app.expenses.Json
import eg.rafeeq.app.storage.KeyValueStore

/**
 * What the device remembers about each synced document, kept in one JSON object under
 * [META_KEY] in the same [KeyValueStore] as the data. It is bookkeeping, not user data,
 * and it is never uploaded.
 *
 * - [DocSyncState.localUpdatedAt]: when this device last changed the document (0 when
 *   the change predates sync — the first-sync rule in [SyncEngine] covers that).
 * - [DocSyncState.lastDownloadedAt]: the `updatedAt` of the last remote envelope applied.
 * - [DocSyncState.lastUploadedHash]: SHA-256 of the last payload uploaded, so a sync
 *   does not re-upload a document that has not changed.
 * - [DocSyncState.firstSyncDone]: the first-sync rule (device in hand wins) has run once
 *   for this document; afterwards plain last-write-wins applies.
 * - [DocSyncState.tooLarge]: the last snapshot did not fit in a Firestore document.
 */
data class DocSyncState(
    val localUpdatedAt: Long = 0L,
    val lastDownloadedAt: Long = 0L,
    val lastUploadedHash: String? = null,
    val firstSyncDone: Boolean = false,
    val tooLarge: Boolean = false,
    /** Per-key last-change millis, stamped on every local write (SyncMerge). */
    val keyTimes: Map<String, Long> = emptyMap(),
    /** Per-key deletion tombstones, so deletes are not resurrected by sync. */
    val deletedKeys: Map<String, Long> = emptyMap()
)

object SyncMeta {
    const val META_KEY = "rfq_sync_meta_v1"

    fun load(store: KeyValueStore): Map<String, DocSyncState> {
        val root = Json.asObject(Json.parse(store.get(META_KEY))) ?: return emptyMap()
        val out = LinkedHashMap<String, DocSyncState>()
        for ((docId, raw) in root) {
            val map = Json.asObject(raw) ?: continue
            fun times(field: String): Map<String, Long> {
                val raw = Json.asObject(map[field]) ?: return emptyMap()
                val outTimes = LinkedHashMap<String, Long>()
                for ((k, v) in raw) Json.number(v)?.let { outTimes[k] = it.toLong() }
                return outTimes
            }
            out[docId] = DocSyncState(
                localUpdatedAt = Json.number(map["localUpdatedAt"])?.toLong() ?: 0L,
                lastDownloadedAt = Json.number(map["lastDownloadedAt"])?.toLong() ?: 0L,
                lastUploadedHash = Json.string(map["lastUploadedHash"]),
                firstSyncDone = Json.bool(map["firstSyncDone"]) ?: false,
                tooLarge = Json.bool(map["tooLarge"]) ?: false,
                keyTimes = times("keyTimes"),
                deletedKeys = times("deletedKeys")
            )
        }
        return out
    }

    fun save(store: KeyValueStore, states: Map<String, DocSyncState>) {
        val root = LinkedHashMap<String, Any?>()
        for ((docId, state) in states) {
            root[docId] = linkedMapOf<String, Any?>(
                "localUpdatedAt" to state.localUpdatedAt,
                "lastDownloadedAt" to state.lastDownloadedAt,
                "lastUploadedHash" to state.lastUploadedHash,
                "firstSyncDone" to state.firstSyncDone,
                "tooLarge" to state.tooLarge,
                "keyTimes" to state.keyTimes,
                "deletedKeys" to state.deletedKeys
            )
        }
        store.set(META_KEY, Json.write(root))
    }

    /** Loads, lets [change] edit the map, saves. The one place meta is written. */
    fun update(store: KeyValueStore, docId: String, change: (DocSyncState) -> DocSyncState) {
        val states = load(store).toMutableMap()
        states[docId] = change(states[docId] ?: DocSyncState())
        save(store, states)
    }
}

/**
 * Which account the sync bookkeeping belongs to. On account switch the meta
 * resets (first-sync rule re-runs) so one account's sync state never drives
 * writes into another account. The account-specific home layout is cleared on a direct switch.
 */
object SyncOwner {
    const val OWNER_KEY = "rfq_sync_owner_uid_v1"

    /** Returns true when the account changed and meta was reset. */
    @Synchronized
    fun bind(store: KeyValueStore, uid: String?): Boolean {
        if (uid.isNullOrBlank()) return false
        val previous = store.get(OWNER_KEY)
        if (previous == uid) return false
        // A direct account switch can bypass the normal logout wipe. Never offer
        // the previous owner's section order as this account's first local edit.
        if (previous != null && store.get(eg.rafeeq.app.storage.HomeOrderStore.KEY) != null) {
            val clear = { eg.rafeeq.app.storage.HomeOrderStore.save(store, null) }
            if (store is SyncingKeyValueStore) store.runSilenced(clear) else clear()
        }
        if (previous != null) {
            val clearPreferences = {
                if (store.get(eg.rafeeq.app.storage.HomeLayoutStore.KEY) != null) {
                    store.remove(eg.rafeeq.app.storage.HomeLayoutStore.KEY)
                    eg.rafeeq.app.storage.HomeLayoutStore.changed()
                }
                if (store.get("rfq_planner_v1") != null) store.remove("rfq_planner_v1")
            }
            if (store is SyncingKeyValueStore) store.runSilenced(clearPreferences) else clearPreferences()
        }
        store.set(OWNER_KEY, uid)
        if (previous != null) {
            store.remove(SyncMeta.META_KEY)
            return true
        }
        return false
    }
}
