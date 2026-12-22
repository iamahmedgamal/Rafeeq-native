package eg.rafeeq.app.sync

import eg.rafeeq.app.expenses.Json
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.vault.VaultBox
import eg.rafeeq.app.vault.VaultDocuments
import eg.rafeeq.app.vault.VaultDocumentsUnreadableException
import eg.rafeeq.app.vault.VaultLock
import eg.rafeeq.app.vault.VaultMeta
import eg.rafeeq.app.vault.VaultRestore

/**
 * The vault's half of sync. One rule governs it: only ciphertext travels.
 *
 * - What is uploaded: the vault meta (`rfq_vault_v2`: salt + iteration count + the
 *   encrypted verifier box) and the sealed documents as they are stored — rows of
 *   `{id, createdAt, enc: {iv, ct}}` — packed in the same `{v, meta, docs}` shape
 *   [VaultRestore.validateVaultBackup] reads. The PIN and the derived AES key are
 *   never in the payload, never in a log, never in a field.
 * - What is NOT uploaded: a document stored in plain text (a row without `enc`).
 *   It stays on this device only, is counted in [VaultSnapshot.skippedPlain], and
 *   syncs once the vault screen seals it (sealing needs the unlocked key, which
 *   sync never holds). Uploading it as-is would put readable personal documents
 *   in the cloud, which is exactly what the vault exists to prevent.
 * - What is downloaded: meta + sealed rows, applied without decrypting anything.
 *   The user unlocks with their PIN afterwards, through the existing
 *   [eg.rafeeq.app.vault.VaultCrypto.open] path — the PIN that opens the restored
 *   vault is the PIN of the device that last uploaded it, because the meta (and
 *   therefore the salt/verifier) travels with the documents.
 *
 * Size: a vault with photos can pass Firestore's 1 MiB document limit. [snapshotPayload]
 * still builds the payload; the engine refuses to upload it and records `tooLarge`
 * (see SYNC.md — the fix is a storage bucket for the images, not a bigger document).
 */
object VaultSync {

    data class VaultSnapshot(val payload: String, val docs: Int, val skippedPlain: Int)

    data class VaultApplyResult(val ok: Boolean, val docs: Int, val error: String? = null)

    /**
     * The current vault as a sync payload, or null when there is no vault at all
     * (no meta and no documents). A vault with meta but zero documents still
     * snapshots: the lock itself is data worth restoring.
     */
    fun snapshotPayload(store: KeyValueStore, docs: VaultDocuments): VaultSnapshot? {
        val lock = VaultLock(store)
        val meta = lock.meta()
        val rows = docs.list()
        if (meta == null && rows.isEmpty()) return null
        val sealed = ArrayList<Map<String, Any?>>(rows.size)
        var skippedPlain = 0
        for (row in rows) {
            if (row["enc"] == null) {
                skippedPlain++
                continue
            }
            sealed.add(row)
        }
        // No lock and nothing sealed: there is no vault here, only plain rows that
        // must never leave the device. Syncing an empty payload would, on another
        // device, look like "the vault was deleted" — so there is nothing to send.
        if (meta == null && sealed.isEmpty()) return null
        val payload = Json.write(
            linkedMapOf<String, Any?>(
                "v" to 2,
                "meta" to meta?.toMap(),
                "docs" to sealed
            )
        )
        return VaultSnapshot(payload = payload, docs = sealed.size, skippedPlain = skippedPlain)
    }

    /**
     * The restore journal: what the vault held before a restore started clearing it.
     *
     * A restore replaces the vault wholesale - clear, then write, then the lock. The rollback in [applyPayload]
     * covers an exception, but not the process being killed between the clear and the writes: the vault is then
     * empty and nothing on disk says why. So the rows and the lock that are about to be replaced are written here
     * first, and the journal is removed only once every new row is stored. [recoverInterruptedRestore] puts them
     * back on the next open. (This is what a constant named JOURNAL_KEY used to imply without a journal behind it.)
     */
    const val JOURNAL_KEY = "rfq_vault_restore_journal_v1"

    private fun writeJournal(store: KeyValueStore, meta: VaultMeta?, rows: List<Map<String, Any?>>) {
        store.set(JOURNAL_KEY, Json.write(linkedMapOf<String, Any?>("v" to 1, "meta" to meta?.toMap(), "docs" to rows)))
    }

    private fun clearJournal(store: KeyValueStore) = store.remove(JOURNAL_KEY)

    const val JOURNAL_BAD_KEY = JOURNAL_KEY + "_bad"

    /**
     * Whether a journal that [recoverInterruptedRestore] refused can never be rolled back, as opposed to failing for
     * a reason that might clear (the documents file was busy, a write threw).
     *
     * The shape checks here are exactly the ones recovery makes: a journal that is not an object, has no docs array,
     * carries a row that is not an object, or carries a meta the reader cannot parse is permanently unreadable. Such
     * a journal used to block every cloud restore for the life of the install, because nothing cleared it (review,
     * 22 Dec). It is moved aside to [JOURNAL_BAD_KEY] instead of deleted, so the old bytes are still there to look at.
     */
    fun journalIsPermanentlyUnreadable(raw: String?): Boolean {
        if (raw == null) return false
        val root = Json.asObject(Json.parse(raw)) ?: return true
        val rows = Json.asArray(root["docs"]) ?: return true
        if (rows.mapNotNull { Json.asObject(it) }.size != rows.size) return true
        return root["meta"] != null && VaultMeta.from(root["meta"]) == null
    }

    /**
     * Puts back the vault a killed restore was replacing, and answers whether it did. Runs before anything reads
     * the documents on the vault screen, and at the start of [applyPayload] so a second attempt starts from the
     * vault that existed rather than from the half-written one.
     *
     * Nothing is touched when the journal is absent, unreadable, or when the documents file cannot be read at all:
     * an unreadable file is not an empty vault to write into.
     */
    fun recoverInterruptedRestore(store: KeyValueStore, docs: VaultDocuments): Boolean {
        val raw = store.get(JOURNAL_KEY) ?: return false
        val root = Json.asObject(Json.parse(raw)) ?: return false
        val rows = Json.asArray(root["docs"]) ?: return false
        val restored = rows.mapNotNull { Json.asObject(it) }
        if (restored.size != rows.size) return false
        val meta = root["meta"]?.let { VaultMeta.from(it) }
        // A journal that HAS a meta the reader cannot parse is not a journal without one: answering null for it
        // deleted the lock (salt and verifier) after putting the rows back, which leaves a vault nobody can open.
        if (root["meta"] != null && meta == null) return false
        val lock = VaultLock(store)
        return try {
            docs.clear()
            for (row in restored) docs.put(row)
            if (meta != null) lock.saveMeta(meta) else lock.removeMeta()
            clearJournal(store)
            true
        } catch (_: VaultDocumentsUnreadableException) {
            false
        } catch (_: Exception) {
            false
        }
    }

    /**
     * Applies a downloaded vault payload: structural checks only, no PIN, no
     * decryption. A sealed row is checked the way [VaultRestore.boxOK] checks it;
     * a plain row is refused outright. Anything malformed refuses
     * the whole payload — a half-restored vault is worse than no restore.
     * On success the local meta and documents are replaced wholesale.
     */
    fun applyPayload(payload: String, store: KeyValueStore, docs: VaultDocuments): VaultApplyResult {
        val root = Json.asObject(Json.parse(payload))
            ?: return VaultApplyResult(false, 0, "bad_payload")
        val version = Json.number(root["v"])?.toInt()
        if (version != 1 && version != 2) return VaultApplyResult(false, 0, "bad_version")
        val meta = root["meta"]?.let { VaultMeta.from(it) }
        if (root["meta"] != null && meta == null) return VaultApplyResult(false, 0, "bad_meta")
        if (meta != null) {
            val iterations = meta.iterations
            val saltOk = meta.salt.length == 24 && meta.salt.all { it.isLetterOrDigit() || it == '+' || it == '/' || it == '=' }
            if (meta.v != 2 || !saltOk || (iterations != null && (iterations < 1000 || iterations > 1000000)) ||
                !VaultRestore.boxOK(meta.verifier)) return VaultApplyResult(false, 0, "bad_meta")
        }
        val rawDocs = Json.asArray(root["docs"]) ?: return VaultApplyResult(false, 0, "bad_docs")
        val checked = ArrayList<Map<String, Any?>>(rawDocs.size)
        val ids = LinkedHashSet<String>()
        for (raw in rawDocs) {
            val row = Json.asObject(raw) ?: return VaultApplyResult(false, 0, "bad_doc")
            val id = Json.string(row["id"])
            if (id.isNullOrEmpty() || id.length > 200 || !ids.add(id)) return VaultApplyResult(false, 0, "bad_doc_id")
            if (Json.number(row["createdAt"]) == null) return VaultApplyResult(false, 0, "bad_doc")
            // Only ciphertext travels, in both directions: a plain row in a
            // downloaded payload is refused, never stored readable. The file
            // import path is where a plain legacy backup belongs, with the
            // person's PIN asked for and the rows sealed on the way in.
            val enc = row["enc"] ?: return VaultApplyResult(false, 0, "plain_doc_refused")
            if (meta == null || !VaultRestore.boxOK(VaultBox.from(enc))) {
                return VaultApplyResult(false, 0, "sealed_without_lock")
            }
            checked.add(row)
        }
        // An empty payload (no lock, no documents) is not a vault: refusing it
        // keeps a download from wiping the vault this device already has.
        if (meta == null && checked.isEmpty()) return VaultApplyResult(false, 0, "empty_vault")
        val lock = VaultLock(store)
        // Wholesale replace, but never half of one: the old lock and rows are
        // kept until every new row is stored, and a failure puts them back.
        // The new lock is saved last, so it never points at documents that
        // are not there yet.
        // A restore killed by a previous crash is undone before this one starts, so the vault being replaced is
        // the one that existed, not the half-written remains of the last attempt. If that undo FAILS the original
        // journal is still the only copy of the vault, so this restore must not run: writing over it would leave
        // nothing to roll back to.
        if (!recoverInterruptedRestore(store, docs)) {
            val raw = store.get(JOURNAL_KEY)
            if (raw != null) {
                // A journal that can never be rolled back is set aside, not left to block every restore from now on
                // (review, 22 Dec): a restore that failed once used to answer restore_incomplete forever, because
                // nothing ever cleared the journal. A journal that might still roll back still blocks, as before.
                if (!journalIsPermanentlyUnreadable(raw)) {
                    return VaultApplyResult(false, 0, "restore_incomplete")
                }
                runCatching { store.set(JOURNAL_BAD_KEY, raw) }
                clearJournal(store)
            }
        }
        val oldMeta = lock.meta()
        // A corrupt local file is not an empty vault to replace. Fail before
        // clear() so the only local copy remains exactly as it was.
        val oldRows = try {
            docs.list()
        } catch (_: VaultDocumentsUnreadableException) {
            return VaultApplyResult(false, 0, "local_vault_unreadable")
        }
        // On disk before the first destructive step: a process killed between clear() and the writes leaves an
        // empty vault, and this is the only thing that can put it back.
        writeJournal(store, oldMeta, oldRows)
        try {
            docs.clear()
            for (row in checked) docs.put(row)
            if (meta != null) lock.saveMeta(meta)
        } catch (e: Exception) {
            try {
                docs.clear()
                for (row in oldRows) docs.put(row)
                if (oldMeta != null) lock.saveMeta(oldMeta) else lock.removeMeta()
            } catch (_: Exception) {
                return VaultApplyResult(false, 0, "restore_incomplete")
            }
            clearJournal(store)
            return VaultApplyResult(false, 0, "restore_failed")
        }
        // Every new row is stored and the lock is saved: the journal has nothing left to protect.
        clearJournal(store)
        return VaultApplyResult(true, checked.size)
    }
}
