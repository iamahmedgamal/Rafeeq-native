package eg.rafeeq.app.sync

import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.vault.VaultDocuments
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
    private val applySettings: ((mode: String?, appTheme: String?, haptic: String?, lang: String?) -> Unit)? = null,
    private val onEvent: ((SyncEvent) -> Unit)? = null,
    private val debounceMs: Long = DEBOUNCE_MS
) {
    val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val passMutex = Mutex()
    private var debounceJob: Job? = null
    private var scheduleGeneration = 0L
    private val pendingUploads = LinkedHashSet<String>()

    /** A local write happened in [docId]: stamp it and schedule a debounced upload.
     *  [key]/[deleted] stamp the per-key time/tombstone SyncMerge merges by. */
    @Synchronized
    fun noteLocalChange(docId: String, key: String? = null, deleted: Boolean = false) {
        val now = clock()
        SyncMeta.update(store, docId) { state ->
            var next = state.copy(localUpdatedAt = now)
            if (key != null) {
                next = if (deleted) {
                    next.copy(
                        keyTimes = next.keyTimes - key,
                        deletedKeys = next.deletedKeys + (key to now)
                    )
                } else {
                    next.copy(
                        keyTimes = next.keyTimes + (key to now),
                        deletedKeys = next.deletedKeys - key
                    )
                }
            }
            next
        }
        pendingUploads.add(docId)
        debounceJob?.cancel()
        val generation = ++scheduleGeneration
        debounceJob = scope.launch {
            delay(debounceMs)
            passMutex.withLock {
                val docs = synchronized(this@SyncEngine) {
                    // A superseded timer may have obtained the mutex just before cancellation.
                    if (generation != scheduleGeneration) return@withLock
                    // Only the waiting timer can be cancelled by the next edit.
                    // Once it claims a batch, that batch must finish independently.
                    debounceJob = null
                    pendingUploads.toList().also { pendingUploads.clear() }
                }
                val uid = backend.currentUid ?: return@withLock
                if (!bindOwner(uid)) return@withLock
                prepareConflicts(uid)
                // The index has to move with these uploads. An edit that went out through the five-second timer left
                // the index at its old stamp, and the other device then skipped the document and never saw the edit
                // (item 5). One read, one write for the whole batch, exactly like a full pass.
                var metaReadable = true
                val readStamps = try {
                    backend.meta(uid)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    metaReadable = false
                    null
                }
                currentCoroutineContext().ensureActive()
                if (!ownerMatches(uid)) return@withLock
                val stamps = LinkedHashMap<String, Long>(readStamps ?: emptyMap())
                // A flush that changed nothing must not write the index (review, 22 Dec): the unconditional write
                // doubled Firestore writes for anyone who types, and it wrote back a snapshot taken seconds earlier,
                // so a newer stamp the other phone had just written for ANOTHER document was replaced with an older
                // one and that phone then skipped the document. One comparison removes both.
                val before = HashMap(stamps)
                for (docId in docs) {
                    if (!ownerMatches(uid)) break
                    syncDoc(docId, uid, null, stamps)
                }
                if (metaReadable && ownerMatches(uid) && stamps != before) writeMetaSafely(stamps, uid)
            }
        }
    }

    /** One full pass over every document, off the main thread. Never throws. */
    suspend fun syncNow(): SyncReport = passMutex.withLock {
        // Pin the whole pass to one confirmed account. No uid = no writes, ever;
        // an account switch mid-pass aborts instead of writing across accounts.
        val uid = backend.currentUid
        if (uid == null) {
            val report = SyncReport(SyncDocs.ALL.associateWith { SyncAction.UNAVAILABLE }, syncConfigured = backend !== NoSyncBackend)
            onEvent?.invoke(SyncEvent(report))
            publishStatus(report, signedIn = false)
            return@withLock report
        }
        if (!bindOwner(uid)) {
            return@withLock SyncReport(SyncDocs.ALL.associateWith { SyncAction.UNAVAILABLE })
        }
        prepareConflicts(uid)
        // One read says which documents changed on the server since this phone last saw them (main, 20 Dec).
        // Null index = an account that has never written one: read every document once, as before, then write it.
        // A read that FAILED is not that account having no index: building the index from local stamps and writing it
        // would replace the account's index with lower ones, and every other device would then skip documents that
        // did change (item 4 of the 22 Dec review).
        var metaFailed = false
        val remoteStamps = try {
            backend.meta(uid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            metaFailed = true
            null
        }
        currentCoroutineContext().ensureActive()
        if (!ownerMatches(uid)) {
            return@withLock SyncReport(SyncDocs.ALL.associateWith { SyncAction.UNAVAILABLE })
        }
        val outcomes = LinkedHashMap<String, SyncAction>()
        // What the index should say after this pass: the stamps it already had, every document this pass uploaded or
        // downloaded, and - when the account has no index yet - whatever the local store already knows, so the index
        // it writes lists every document rather than only the ones that happened to move. One write for the whole
        // pass, and none when nothing moved.
        val stamps = LinkedHashMap<String, Long>(remoteStamps ?: emptyMap())
        if (remoteStamps == null && !metaFailed) {
            val known = SyncMeta.load(store)
            for (docId in SyncDocs.ALL) {
                val state = known[docId] ?: continue
                val stamp = maxOf(state.lastDownloadedAt, state.localUpdatedAt)
                if (stamp > 0L) stamps[docId] = stamp
            }
        }
        for (docId in SyncDocs.ALL) {
            if (!ownerMatches(uid)) {
                outcomes[docId] = SyncAction.UNAVAILABLE
                continue
            }
            val result = syncDoc(docId, uid, remoteStamps?.get(docId), stamps)
            outcomes[docId] = if (ownerMatches(uid)) result else SyncAction.UNAVAILABLE
        }
        // Written when the account has no index at all, even if this pass had nothing to add: an index is what makes
        // the next pass one read instead of one read per document in SyncDocs.ALL, and a new account that only ever
        // reads would otherwise never get one. Never written on top of an index that could not be read.
        if (!metaFailed && ownerMatches(uid) && (remoteStamps == null || stamps != remoteStamps)) {
            writeMetaSafely(stamps, uid)
        }
        if (!ownerMatches(uid)) {
            passConflicts.clear()
            return@withLock SyncReport(SyncDocs.ALL.associateWith { SyncAction.UNAVAILABLE })
        }
        val report = SyncReport(outcomes, conflicts = passConflicts.toList())
        passConflicts.clear()
        onEvent?.invoke(SyncEvent(report))
        publishStatus(report, signedIn = true)
        report
    }

    /** The owner marker is serialized with SyncOwner.bind and checked outside every awaited remote operation. */
    private fun ownerMatches(uid: String): Boolean =
        backend.currentUid == uid && store.get(SyncOwner.OWNER_KEY) == uid

    private fun bindOwner(uid: String): Boolean = synchronized(SyncOwner) {
        if (backend.currentUid != uid) false
        else {
            SyncOwner.bind(store, uid)
            ownerMatches(uid)
        }
    }

    private fun updateOwnedMeta(uid: String, docId: String, change: (DocSyncState) -> DocSyncState) {
        synchronized(SyncOwner) {
            if (ownerMatches(uid)) SyncMeta.update(store, docId, change)
        }
    }

    private suspend fun writeMetaSafely(stamps: Map<String, Long>, uid: String) {
        currentCoroutineContext().ensureActive()
        if (!ownerMatches(uid)) return
        try {
            backend.writeMeta(stamps, uid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // A later pass retries the index without risking a guessed overwrite.
        }
    }

    private val passConflicts = ArrayList<SyncMerge.Conflict>()
    private var conflictsOwner: String? = null
    private fun prepareConflicts(uid: String) {
        if (conflictsOwner != uid) passConflicts.clear()
        conflictsOwner = uid
    }

    private fun publishStatus(report: SyncReport, signedIn: Boolean) {
        val states = SyncMeta.load(store)
        SyncStatusHolder.publish(
            SyncStatus(
                tooLargeDocs = SyncDocs.ALL.filter { states[it]?.tooLarge == true },
                conflicts = report.conflicts,
                lastPassAt = clock(),
                signedIn = signedIn
            )
        )
    }

    fun launchSyncNow() {
        scope.launch { syncNow() }
    }

    fun stop() {
        scope.coroutineContext[Job]?.cancel()
    }

    private suspend fun syncDoc(
        docId: String,
        uid: String,
        remoteStamp: Long? = null,
        stamps: MutableMap<String, Long> = LinkedHashMap()
    ): SyncAction {
        currentCoroutineContext().ensureActive()
        if (!ownerMatches(uid)) return SyncAction.UNAVAILABLE
        // Only the skip decision reads the state from before the download. Everything that is merged, applied or
        // uploaded is built AFTER it: the read takes seconds on mobile data, and a write made in that window used to
        // be overwritten with the snapshot taken before it (item 3).
        val before = SyncMeta.load(store)[docId] ?: DocSyncState()
        // The index already says nothing changed on the server since this phone's last download: skip the read.
        // A stamp of 0 or null means unknown, and unknown is read.
        val nothingNewRemote = remoteStamp != null && remoteStamp in 1..before.lastDownloadedAt
        // Whether the read below actually happened, and whether it failed. "Could not read" must never be treated as
        // "nothing there": a write on top of a document we could not read is how the other device's keys disappear.
        var readFailed = false
        val remote = if (nothingNewRemote) {
            null
        } else {
            val raw = try {
                backend.download(docId, uid)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                readFailed = true
                null
            }
            if (raw != null && (raw.schemaVersion != SyncDocs.SCHEMA_VERSION || raw.payload.isBlank())) {
                // A document this build cannot read is not an empty document.
                readFailed = true
            }
            raw?.takeIf { it.schemaVersion == SyncDocs.SCHEMA_VERSION && it.payload.isNotBlank() }
        }
        // The network read suspended: its response may now belong to a former account.
        currentCoroutineContext().ensureActive()
        if (!ownerMatches(uid)) return SyncAction.UNAVAILABLE
        // The index this pass writes records what the account actually holds, so a document that was read is stamped
        // with the version that was read, not with a local guess - and one that could not be read is not stamped at
        // all, because a stamp for it would hide its next change from every other device (item 4).
        if (remote != null) stamps[docId] = maxOf(stamps[docId] ?: 0L, remote.updatedAt)
        if (readFailed) {
            stamps.remove(docId)
            return SyncAction.FAILED
        }

        val state = SyncMeta.load(store)[docId] ?: DocSyncState()
        val localPayload = try {
            SyncPayloads.build(docId, store, vaultDocs)
        } catch (e: Exception) {
            return SyncAction.FAILED
        }

        if (localPayload == null) {
            if (remote != null && remote.updatedAt > state.lastDownloadedAt) {
                return if (applyRemote(docId, remote, uid)) {
                    markApplied(docId, remote.updatedAt, uid, remote.payload)
                    SyncAction.DOWNLOADED
                } else {
                    SyncAction.FAILED
                }
            }
            markFirstSyncDone(docId, uid)
            return SyncAction.UP_TO_DATE
        }
        // A document too large to upload can still be RECEIVED. Returning here for good left a person at the size
        // limit never receiving another change for the rest of the install (item 9); only "nothing newer to take"
        // stops here now.
        if (SyncDocs.payloadTooLarge(localPayload)) {
            updateOwnedMeta(uid, docId) { it.copy(tooLarge = true) }
            if (remote == null || remote.updatedAt <= state.lastDownloadedAt) {
                updateOwnedMeta(uid, docId) { it.copy(firstSyncDone = true) }
                return SyncAction.SKIPPED_TOO_LARGE
            }
            // Too large to upload is not permission to overwrite (review, 22 Dec): applyRemote replaces every local
            // key with the account's, and a document at the size limit can never be uploaded from here, so the edits
            // made on this phone since the last download were destroyed on the device as well as lost from the
            // account. Merge what the account holds into what is here and apply only the merged payload; nothing is
            // uploaded from this branch, ever.
            val mergedTooLarge = if (SyncMerge.isMergeable(localPayload)) {
                SyncMerge.merge(
                    docId, withSidecars(localPayload, state), localKeyTime(state),
                    remote.payload, remote.updatedAt, state.lastDownloadedAt
                )
            } else null
            if (mergedTooLarge != null) {
                passConflicts.addAll(mergedTooLarge.conflicts)
                // The merged payload is written even when it is still over the limit: it is a LOCAL write of bytes
                // that are already on this phone, it carries the edit made here, and it is the only way the account's
                // newer keys reach a document this build can never upload. Refusing to write kept the local edit but
                // silently dropped the account's, which is the same loss in the other direction.
                return if (applyRemote(docId, SyncEnvelope(updatedAt = remote.updatedAt, payload = mergedTooLarge.payload), uid)) {
                    if (!mergedTooLarge.changedRemote && !SyncDocs.payloadTooLarge(mergedTooLarge.payload)) {
                        // Remote data fully covers the merged local keys, and the new payload actually fits.
                        markApplied(docId, remote.updatedAt, uid, remote.payload)
                        SyncAction.DOWNLOADED
                    } else {
                        // A local merge with unsent data is not a cloud backup.
                        updateOwnedMeta(uid, docId) {
                            it.copy(lastDownloadedAt = remote.updatedAt, firstSyncDone = true, tooLarge = true)
                        }
                        SyncAction.SKIPPED_TOO_LARGE
                    }
                } else {
                    SyncAction.FAILED
                }
            }
            // Whole-list / incompatible documents cannot be merged safely. Keep the local bytes intact and let
            // the user resolve the size problem; never silently replace an unbacked-up local copy.
            return SyncAction.SKIPPED_TOO_LARGE
        }
        // Key/value groups merge per key/row (SyncMerge) instead of whole-doc LWW,
        // once the first-sync rule has run. Local sidecars come from meta stamps.
        if (remote != null && state.firstSyncDone && SyncMerge.isMergeable(localPayload)) {
            val localWithSidecars = withSidecars(localPayload, state)
            // Last point both sides agreed on. Including localUpdatedAt here made
            // localTime > agreedAt impossible, so conflicts were never reported.
            val agreedAt = state.lastDownloadedAt
            val merged = SyncMerge.merge(
                docId, localWithSidecars, localKeyTime(state),
                remote.payload, remote.updatedAt, agreedAt
            )
            if (merged != null) {
                passConflicts.addAll(merged.conflicts)
                if (SyncDocs.payloadTooLarge(merged.payload)) {
                    updateOwnedMeta(uid, docId) { it.copy(tooLarge = true) }
                    return SyncAction.SKIPPED_TOO_LARGE
                }
                var ok = true
                if (merged.changedLocal) {
                    ok = applyRemote(docId, SyncEnvelope(updatedAt = remote.updatedAt, payload = merged.payload), uid)
                }
                if (ok && merged.changedRemote) {
                    ok = upload(docId, merged.payload, uid, stamps)
                }
                if (!ok) return SyncAction.FAILED
                // The stored hash has to be the one a later pass computes from the local store: the plain build,
                // without the keyTimes/deletedKeys sidecars this merge just added. Storing the sidecar hash made the
                // dedupe miss forever, so every pass re-read and re-wrote every mergeable document (item 6).
                val hash = runCatching { SyncPayloads.build(docId, store, vaultDocs) }.getOrNull()
                    ?.let { sha256Hex(it) } ?: sha256Hex(localPayload)
                updateOwnedMeta(uid, docId) {
                    it.copy(
                        lastUploadedHash = hash,
                        lastDownloadedAt = maxOf(it.lastDownloadedAt, remote.updatedAt),
                        tooLarge = false
                    )
                }
                return when {
                    merged.changedLocal && merged.changedRemote -> SyncAction.MERGED
                    merged.changedLocal -> SyncAction.DOWNLOADED
                    merged.changedRemote -> SyncAction.UPLOADED
                    else -> SyncAction.UP_TO_DATE
                }
            }
        }
        val localHash = sha256Hex(localPayload)
        if (remote == null) {
            if (state.lastUploadedHash != localHash) {
                if (readFailed) return SyncAction.FAILED
                // Read skipped because the index said nothing new: read it now, because this pass is about to write.
                val toSend = if (nothingNewRemote) {
                    mergedForUpload(docId, localPayload, uid, state, null) ?: return SyncAction.FAILED
                } else {
                    localPayload
                }
                // The edit timestamp first, then the return (review v4, fb57b22d): the merge left `return val at =`
                // on one line, which does not parse. `at` is the local edit time for the home order and -1 otherwise.
                val at = if (docId == SyncDocs.HOME_ORDER && state.localUpdatedAt > 0L) state.localUpdatedAt else -1L
                return if (upload(docId, toSend, uid, stamps, at = at)) {
                    markUploaded(docId, localHash, uid, at = at)
                    SyncAction.UPLOADED
                } else {
                    SyncAction.FAILED
                }
            }
            markFirstSyncDone(docId, uid)
            return SyncAction.UP_TO_DATE
        }
        // A restored install can have a stale local list. Use the normal edit-time
        // comparison even on first contact. An identical list needs no write.
        if (docId == SyncDocs.HOME_ORDER && sha256Hex(remote.payload) == localHash) {
            markApplied(docId, remote.updatedAt, uid, remote.payload)
            return SyncAction.UP_TO_DATE
        }
        if (!state.firstSyncDone && docId != SyncDocs.HOME_ORDER) {
            // Both sides hold pre-sync data: the merge decides per key. A key the user edited here carries its own
            // stamp and wins; a key with no stamp at all goes to the account, because "now" made this device win
            // every key the app itself wrote before the first sync (onboarding choices, toggles, a chosen city) and
            // upload it over the account's value (review, 22 Dec, REGRESSION 3). Keys only the account has are
            // carried through the merge rather than deleted by the first upload.
            if (readFailed) return SyncAction.FAILED
            val toSend = mergedForUpload(docId, localPayload, uid, state, remote) ?: return SyncAction.FAILED
            // The merged payload is what both sides now hold, so it is written here too: uploading it without
            // applying it left the phone showing its own value while the account held the merged one, and the next
            // pass uploaded the phone's copy again.
            if (toSend != localPayload &&
                !applyRemote(docId, SyncEnvelope(updatedAt = remote.updatedAt, payload = toSend), uid)
            ) {
                return SyncAction.FAILED
            }
            return if (upload(docId, toSend, uid, stamps)) {
                markUploaded(docId, sha256Hex(toSend), uid)
                updateOwnedMeta(uid, docId) { it.copy(firstSyncDone = true) }
                SyncAction.FIRST_SYNC_LOCAL_WIN
            } else {
                SyncAction.FAILED
            }
        }
        // `>=` on purpose: at an equal timestamp the account wins. A shape that does not merge per key - homeOrder and
        // chats are one ordered list and one list of conversations - is decided entirely by this comparison, so with a
        // strict `>` a tie let this phone upload its own list over the other device's and lose it silently.
        if (remote.updatedAt >= state.localUpdatedAt &&
            remote.updatedAt > state.lastDownloadedAt &&
            sha256Hex(remote.payload) != localHash
        ) {
            return if (applyRemote(docId, remote, uid)) {
                markApplied(docId, remote.updatedAt, uid, remote.payload)
                SyncAction.DOWNLOADED
            } else {
                SyncAction.FAILED
            }
        }
        // And the strict side here: this phone uploads only when it is genuinely newer than the account. The envelope
        // carries the EDIT time, not the upload time: a document edited at 09:00 and uploaded at 10:30 used to beat a
        // 10:00 edit from the other phone and delete it (item 8).
        if (state.lastUploadedHash != localHash && state.localUpdatedAt > remote.updatedAt) {
            return if (upload(docId, localPayload, uid, stamps, at = state.localUpdatedAt)) {
                markUploaded(docId, localHash, uid, at = state.localUpdatedAt)
                SyncAction.UPLOADED
            } else {
                SyncAction.FAILED
            }
        }
        return SyncAction.UP_TO_DATE
    }

    /**
     * The time an unstamped local key is given: the last point both sides agreed on, never the time of an unrelated
     * edit. A key with no stamp has not been changed on this phone since the last sync, so its value is exactly what
     * the account had at that point; using localUpdatedAt instead made it look as new as the newest edit of any other
     * key, and a stale local value then overwrote a newer edit from the other phone (item 1).
     *
     * Before the first sync of a document there is no agreed point to give an unstamped key. "Now" looked like the
     * device winning, but a new phone or a reinstall that signs into an EXISTING account is indistinguishable here
     * from an install-over-update (review, 22 Dec): every key the app itself wrote before the first sync (onboarding
     * choices, toggles, a chosen city) took "now", won, and was uploaded over the account's value. So an unstamped
     * key on a never-synced document is given 0 and the account keeps it; a key the user actually edited carries its
     * own stamp from the keyTimes sidecar and still wins on its own time.
     */
    private fun localKeyTime(state: DocSyncState): Long =
        if (state.firstSyncDone) state.lastDownloadedAt else 0L

    /**
     * What to upload: this phone's payload merged into what the account already holds.
     *
     * `payload` is one string in one document, and the web writes the same document. Uploading ours as-is deletes every
     * key the other side wrote and never told us about, silently. So a write is always a read-modify-write, and a read
     * that fails means no write at all - except when the document genuinely does not exist, which is a first write, not
     * a delete (main, 20 Dec 2026).
     */
    private suspend fun mergedForUpload(
        docId: String,
        localPayload: String,
        uid: String,
        state: DocSyncState,
        known: SyncEnvelope?
    ): String? {
        val remote = known ?: try {
            backend.download(docId, uid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Could not read it, so it must not be written: that write is exactly the silent delete this guards against.
            return null
        } ?: return localPayload.takeIf { ownerMatches(uid) }
        currentCoroutineContext().ensureActive()
        if (!ownerMatches(uid)) return null
        // A document this build cannot read is not a document it may write over. The download path already refuses a
        // foreign schema; without the same check here, the upload path merged into one and wrote it back in this
        // build's shape, dropping every field the newer schema carries.
        if (remote.schemaVersion != SyncDocs.SCHEMA_VERSION || remote.payload.isBlank()) return null
        if (!SyncMerge.isMergeable(localPayload) || !SyncMerge.isMergeable(remote.payload)) return localPayload
        val merged = SyncMerge.merge(
            docId,
            withSidecars(localPayload, state),
            localKeyTime(state),
            remote.payload,
            remote.updatedAt,
            state.lastDownloadedAt
        ) ?: return localPayload
        return if (SyncDocs.payloadTooLarge(merged.payload)) null else merged.payload
    }

    private suspend fun upload(
        docId: String,
        payload: String,
        uid: String,
        stamps: MutableMap<String, Long> = LinkedHashMap(),
        /** The edit time the envelope carries; -1 means now (an upload that follows its own change immediately). */
        at: Long = -1L
    ): Boolean {
        currentCoroutineContext().ensureActive()
        if (!ownerMatches(uid)) return false
        val envelope = SyncEnvelope(updatedAt = if (at >= 0L) at else clock(), payload = payload)
        val ok = try {
            backend.upload(docId, envelope, uid)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
        currentCoroutineContext().ensureActive()
        if (!ownerMatches(uid)) return false
        // The stamp is recorded here and written to the index once, after the pass: a stamp for a write that failed
        // would hide a real change from every other device, so only a landed write adds one.
        if (ok) stamps[docId] = envelope.updatedAt
        return ok
    }

    /** Applies a downloaded envelope without marking anything dirty. */
    private suspend fun applyRemote(docId: String, remote: SyncEnvelope, uid: String): Boolean {
        currentCoroutineContext().ensureActive()
        // Binding another owner and applying this payload cannot overlap. Check both UID and local owner immediately
        // before mutating any local bytes, not just before the earlier network read.
        val ok = synchronized(SyncOwner) {
            if (!ownerMatches(uid)) false
            else try {
                var applied = false
                silenced { applied = SyncPayloads.apply(docId, remote.payload, store, vaultDocs) }
                applied
            } catch (e: Exception) {
                false
            }
        }
        if (!ok || !ownerMatches(uid)) return false
        if (docId == SyncDocs.SETTINGS) {
            // The in-memory AppSettings was built from the store at launch; the store
            // alone changing would not show until restart. Reuse its own setters so
            // validation stays in one place. Runs on Main: it touches Compose state.
            withContext(Dispatchers.Main) {
                synchronized(SyncOwner) {
                    if (ownerMatches(uid)) {
                        try {
                            silenced {
                                applySettings?.invoke(
                                    store.get("theme"),
                                    store.get("rfq_app_theme"),
                                    store.get("rfq_haptic_level"),
                                    store.get("rfq_lang")
                                )
                            }
                        } catch (e: Exception) {
                        }
                    }
                    Unit
                }
            }
        }
        return ownerMatches(uid)
    }

    /** Adds meta keyTimes/deletedKeys sidecars to a keys payload for upload/merge. */
    private fun withSidecars(payload: String, state: DocSyncState): String {
        if (state.keyTimes.isEmpty() && state.deletedKeys.isEmpty()) return payload
        val root = eg.rafeeq.app.expenses.Json.asObject(
            eg.rafeeq.app.expenses.Json.parse(payload)
        ) ?: return payload
        val out = LinkedHashMap<String, Any?>(root)
        if (state.keyTimes.isNotEmpty()) out["keyTimes"] = state.keyTimes
        if (state.deletedKeys.isNotEmpty()) out["deletedKeys"] = state.deletedKeys
        return eg.rafeeq.app.expenses.Json.write(out)
    }

    private fun markApplied(docId: String, remoteUpdatedAt: Long, uid: String, payload: String) {
        updateOwnedMeta(uid, docId) {
            it.copy(
                lastDownloadedAt = remoteUpdatedAt,
                // Do not echo a restored order, or suppress a subsequent move back to an older layout.
                lastUploadedHash = if (docId == SyncDocs.HOME_ORDER) sha256Hex(payload) else it.lastUploadedHash,
                localUpdatedAt = remoteUpdatedAt,
                firstSyncDone = true,
                tooLarge = false
            )
        }
    }

    private fun markUploaded(docId: String, hash: String, uid: String, at: Long = -1L) {
        val now = clock()
        updateOwnedMeta(uid, docId) {
            // `at` is the edit time the envelope just carried. Setting it to "now" instead made a document edited at
            // 09:00 look edited at its upload time 10:30, so a later edit from the other phone lost to it (item 8).
            it.copy(lastUploadedHash = hash, localUpdatedAt = if (at >= 0L) at else now, firstSyncDone = true, tooLarge = false)
        }
    }

    private fun markFirstSyncDone(docId: String, uid: String) {
        updateOwnedMeta(uid, docId) { it.copy(firstSyncDone = true) }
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
    MERGED,
    SKIPPED_TOO_LARGE,
    FAILED,
    UNAVAILABLE
}

data class SyncReport(
    val outcomes: Map<String, SyncAction>,
    val conflicts: List<SyncMerge.Conflict> = emptyList(),
    val syncConfigured: Boolean = true
) {
    val uploaded get() = outcomes.count { it.value == SyncAction.UPLOADED }
    val downloaded get() = outcomes.count { it.value == SyncAction.DOWNLOADED }
    val failed get() = outcomes.count { it.value == SyncAction.FAILED }
}

data class SyncEvent(val report: SyncReport)
