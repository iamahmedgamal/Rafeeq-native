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
    val tooLarge: Boolean = false
)

object SyncMeta {
    const val META_KEY = "rfq_sync_meta_v1"

    fun load(store: KeyValueStore): Map<String, DocSyncState> {
        val root = Json.asObject(Json.parse(store.get(META_KEY))) ?: return emptyMap()
        val out = LinkedHashMap<String, DocSyncState>()
        for ((docId, raw) in root) {
            val map = Json.asObject(raw) ?: continue
            out[docId] = DocSyncState(
                localUpdatedAt = Json.number(map["localUpdatedAt"])?.toLong() ?: 0L,
                lastDownloadedAt = Json.number(map["lastDownloadedAt"])?.toLong() ?: 0L,
                lastUploadedHash = Json.string(map["lastUploadedHash"]),
                firstSyncDone = Json.bool(map["firstSyncDone"]) ?: false,
                tooLarge = Json.bool(map["tooLarge"]) ?: false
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
                "tooLarge" to state.tooLarge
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
