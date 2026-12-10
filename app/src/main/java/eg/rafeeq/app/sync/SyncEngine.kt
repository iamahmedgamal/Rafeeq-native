package eg.rafeeq.app.sync

import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.vault.VaultDocuments
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.security.MessageDigest

/**
 * Offline-first user-data sync (Instinct review, item 2).
 *
 * The local stores are the source of truth for reads: nothing here ever blocks a
 * screen, and a failed or absent cloud changes nothing on screen. The cloud is a
 * backup that a reinstall restores from.
 *
 * Merge rule, per document (see SYNC.md for the full reasoning):
 * - first sync of a document where BOTH sides hold data: the device in hand wins
 *   (its data is uploaded, the remote is not applied). The true age of pre-sync
 *   local data is unknowable — it has no timestamp — so overwriting it with the
 *   remote would silently delete the data the user is looking at.
 * - afterwards: last-write-wins on `updatedAt`. A remote envelope newer than the
 *   last local change (and newer than the last applied download) is applied; a
 *   local document that changed since its last upload is uploaded.
 * - a document whose payload hashes to the last uploaded hash is never re-uploaded,
 *   and a remote identical to local is never re-applied.
 * - an envelope with a foreign `schemaVersion`, or a payload that does not parse,
 *   is ignored, never applied.
 *
 * Uploads happen three ways: [syncNow] (launch, sign-in, resume), and debounced
 * 5 seconds after a local write ([noteLocalChange], fed by [SyncingKeyValueStore]).
 */
class SyncEngine(
    private val store: KeyValueStore,
    private val backend: SyncBackend,
    private val vaultDocs: VaultDocuments?,
    private val clock: () -> Long = { System.currentTimeMillis() },
    /** Runs a block with dirty-marking off; MainActivity passes the store wrapper's. */
    private val silenced: (block: () -> Unit) -> Unit = { it() },
    /** Applies downloaded settings to the in-memory AppSettings (runs on Main). */
    private val applySettings: ((mode: String?, appTheme: String?, haptic: String?) -> Unit)? = null,
    private val onEvent: ((SyncEvent) -> Unit)? = null
) {
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private var debounceJob: Job? = null
    private val pendingUploads = LinkedHashSet<String>()

    /** A local write happened in [docId]: stamp it and schedule a debounced upload. */
    @Synchronized
    fun noteLocalChange(docId: String) {
        val now = clock()
        SyncMeta.update(store, docId) { it.copy(localUpdatedAt = now) }
        pendingUploads.add(docId)
        debounceJob?.cancel()
        debounceJob = scope.launch {
            delay(DEBOUNCE_MS)
            val docs = synchronized(this@SyncEngine) {
                pendingUploads.toList().also { pendingUploads.clear() }
            }
            for (docId in docs) syncDoc(docId)
        }
    }

    /** One full pass over every document, off the main thread. Never throws. */
    suspend fun syncNow(): SyncReport {
        if (!backend.available) {
            val report = SyncReport(SyncDocs.ALL.associateWith { SyncAction.UNAVAILABLE })
            onEvent?.invoke(SyncEvent(report))
            return report
        }
        val outcomes = LinkedHashMap<String, SyncAction>()
        for (docId in SyncDocs.ALL) outcomes[docId] = syncDoc(docId)
        val report = SyncReport(outcomes)
        onEvent?.invoke(SyncEvent(report))
        return report
    }

    fun launchSyncNow() {
        scope.launch { syncNow() }
    }

    fun stop() {
        scope.coroutineContext[Job]?.cancel()
    }

    private suspend fun syncDoc(docId: String): SyncAction {
        val state = SyncMeta.load(store)[docId] ?: DocSyncState()
        val localPayload = try {
            SyncPayloads.build(docId, store, vaultDocs)
        } catch (e: Exception) {
            null
        }
        val remote = try {
            backend.download(docId)
        } catch (e: Exception) {
            null
        }?.takeIf { it.schemaVersion == SyncDocs.SCHEMA_VERSION && it.payload.isNotBlank() }

        if (localPayload == null) {
            if (remote != null && remote.updatedAt > state.lastDownloadedAt) {
                return if (applyRemote(docId, remote)) {
                    markApplied(docId, remote.updatedAt)
                    SyncAction.DOWNLOADED
                } else {
                    SyncAction.FAILED
                }
            }
            markFirstSyncDone(docId)
            return SyncAction.UP_TO_DATE
        }
        if (localPayload.length > SyncDocs.MAX_PAYLOAD_CHARS) {
            SyncMeta.update(store, docId) { it.copy(tooLarge = true, firstSyncDone = true) }
            return SyncAction.SKIPPED_TOO_LARGE
        }
        val localHash = sha256Hex(localPayload)
        if (remote == null) {
            if (state.lastUploadedHash != localHash) {
                return if (upload(docId, localPayload)) {
                    markUploaded(docId, localHash)
                    SyncAction.UPLOADED
                } else {
                    SyncAction.FAILED
                }
            }
            markFirstSyncDone(docId)
            return SyncAction.UP_TO_DATE
        }
        if (!state.firstSyncDone) {
            // Both sides hold pre-sync data: the device in hand wins (see class note).
            return if (upload(docId, localPayload)) {
                markUploaded(docId, localHash)
                SyncMeta.update(store, docId) { it.copy(firstSyncDone = true) }
                SyncAction.FIRST_SYNC_LOCAL_WIN
            } else {
                SyncAction.FAILED
            }
        }
        if (remote.updatedAt > state.localUpdatedAt &&
            remote.updatedAt > state.lastDownloadedAt &&
            sha256Hex(remote.payload) != localHash
        ) {
            return if (applyRemote(docId, remote)) {
                markApplied(docId, remote.updatedAt)
                SyncAction.DOWNLOADED
            } else {
                SyncAction.FAILED
            }
        }
        if (state.lastUploadedHash != localHash && state.localUpdatedAt >= remote.updatedAt) {
            return if (upload(docId, localPayload)) {
                markUploaded(docId, localHash)
                SyncAction.UPLOADED
            } else {
                SyncAction.FAILED
            }
        }
        return SyncAction.UP_TO_DATE
    }

    private suspend fun upload(docId: String, payload: String): Boolean {
        val envelope = SyncEnvelope(updatedAt = clock(), payload = payload)
        return try {
            backend.upload(docId, envelope)
        } catch (e: Exception) {
            false
        }
    }

    /** Applies a downloaded envelope without marking anything dirty. */
    private suspend fun applyRemote(docId: String, remote: SyncEnvelope): Boolean {
        val ok = try {
            var applied = false
            silenced { applied = SyncPayloads.apply(docId, remote.payload, store, vaultDocs) }
            applied
        } catch (e: Exception) {
            false
        }
        if (!ok) return false
        if (docId == SyncDocs.SETTINGS) {
            // The in-memory AppSettings was built from the store at launch; the store
            // alone changing would not show until restart. Reuse its own setters so
            // validation stays in one place. Runs on Main: it touches Compose state.
            withContext(Dispatchers.Main) {
                try {
                    silenced {
                        applySettings?.invoke(
                            store.get("theme"),
                            store.get("rfq_app_theme"),
                            store.get("rfq_haptic_level")
                        )
                    }
                } catch (e: Exception) {
                }
            }
        }
        return true
    }

    private fun markApplied(docId: String, remoteUpdatedAt: Long) {
        SyncMeta.update(store, docId) {
            it.copy(
                lastDownloadedAt = remoteUpdatedAt,
                localUpdatedAt = remoteUpdatedAt,
                firstSyncDone = true,
                tooLarge = false
            )
        }
    }

    private fun markUploaded(docId: String, hash: String) {
        val now = clock()
        SyncMeta.update(store, docId) {
            it.copy(lastUploadedHash = hash, localUpdatedAt = now, firstSyncDone = true, tooLarge = false)
        }
    }

    private fun markFirstSyncDone(docId: String) {
        SyncMeta.update(store, docId) { it.copy(firstSyncDone = true) }
    }

    private fun sha256Hex(text: String): String {
        val digest = MessageDigest.getInstance("SHA-256")
            .digest(text.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { b -> "%02x".format(b) }
    }

    companion object {
        const val DEBOUNCE_MS = 5_000L
    }
}

enum class SyncAction {
    UPLOADED,
    DOWNLOADED,
    UP_TO_DATE,
    FIRST_SYNC_LOCAL_WIN,
    SKIPPED_TOO_LARGE,
    FAILED,
    UNAVAILABLE
}

data class SyncReport(val outcomes: Map<String, SyncAction>) {
    val uploaded get() = outcomes.count { it.value == SyncAction.UPLOADED }
    val downloaded get() = outcomes.count { it.value == SyncAction.DOWNLOADED }
    val failed get() = outcomes.count { it.value == SyncAction.FAILED }
}

data class SyncEvent(val report: SyncReport)
