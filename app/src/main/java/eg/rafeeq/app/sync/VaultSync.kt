package eg.rafeeq.app.sync

import eg.rafeeq.app.expenses.Json
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.vault.VaultBox
import eg.rafeeq.app.vault.VaultCrypto
import eg.rafeeq.app.vault.VaultRecoveryFlow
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
 * - If any document is plain or invalid, the whole backup is refused. Uploading a
 *   filtered subset would overwrite the person's last good backup with missing documents.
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
    @Synchronized
    fun snapshotPayload(store: KeyValueStore, docs: VaultDocuments): VaultSnapshot? {
        if (hasPendingJournal(store)) throw VaultDocumentsUnreadableException()
        val meta = VaultLock(store).meta()
        val rows = docs.list()
        if (meta == null && rows.isEmpty()) return null
        if (meta == null || !metaOK(meta) || keepable(rows).size != rows.size) throw VaultDocumentsUnreadableException()
        return VaultSnapshot(
            Json.write(linkedMapOf("v" to 2, "meta" to meta.toMap(), "docs" to rows)),
            rows.size, 0
        )
    }

    /**
     * The rows a backup can carry: sealed, well formed, one per id.
     *
     * [snapshotPayload] refuses the vault unless every row is one of these, and [dropDamaged] keeps exactly
     * these, so "what the backup would upload" and "what survives a cleanup" are one rule, not two.
     */
    private fun keepable(rows: List<Map<String, Any?>>): List<Map<String, Any?>> {
        val seen = HashSet<String>()
        return rows.filter { row ->
            val id = Json.string(row["id"])
            row["enc"] != null && !id.isNullOrEmpty() &&
                VaultRestore.boxOK(VaultBox.from(row["enc"])) &&
                Json.number(row["createdAt"]) != null &&
                row.keys.all { it in setOf("id", "createdAt", "enc") } &&
                seen.add(id)
        }
    }

    /** What stops a backup when the cause is the vault's own rows, not the connection. */
    sealed interface Refusal {
        /** Readable rows a key can still seal, [docs] of them. */
        data class Sealable(val docs: Int) : Refusal
        /** Rows no key can fix: no id, an envelope this build cannot read, or the same id twice. */
        data class Damaged(val docs: Int) : Refusal
        /** Not a row problem: the file cannot be read, or a rekey/restore is still pending. */
        object None : Refusal
    }

    /**
     * Why a backup was refused, when the reason is the vault's own rows.
     *
     * A readable row with an id is [Refusal.Sealable]: the screen seals it with the key in hand and backs up
     * again. Anything else the backup would not carry is [Refusal.Damaged], and the screen names it and
     * offers a way out (export, then drop) instead of the old «جرّب تاني», which could never work.
     */
    fun refusal(store: KeyValueStore, docs: VaultDocuments): Refusal {
        if (hasPendingJournal(store)) return Refusal.None
        val rows = try {
            docs.list()
        } catch (_: Exception) {
            return Refusal.None
        }
        val sealable = rows.count { it["enc"] == null && !Json.string(it["id"]).isNullOrBlank() }
        if (sealable > 0) return Refusal.Sealable(sealable)
        val damaged = rows.size - keepable(rows).size
        return if (damaged > 0) Refusal.Damaged(damaged) else Refusal.None
    }

    /**
     * Drops every row a backup cannot carry and answers how many went.
     *
     * Only the person asks for this, and only after the screen has offered the export: a row that cannot be
     * read or repaired is the only thing between them and a working Drive copy, but dropping it is still
     * deleting their data, so it is never automatic. The replace is journaled like every other, so a kill in
     * the middle puts the rows back.
     */
    @Synchronized
    fun dropDamaged(store: KeyValueStore, docs: VaultDocuments): Int {
        if (hasPendingJournal(store)) return 0
        val meta = VaultLock(store).meta() ?: return 0
        val rows = try {
            docs.list()
        } catch (_: Exception) {
            return 0
        }
        val keep = keepable(rows)
        val dropped = rows.size - keep.size
        if (dropped == 0) return 0
        val applied = journaledReplace(
            store, docs, rows, keep,
            mapOf(VaultCrypto.VAULT_META_KEY to Json.write(meta.toMap()))
        )
        return if (applied.ok) dropped else 0
    }

    private fun metaOK(meta: VaultMeta): Boolean {
        val iterations = meta.iterations
        return meta.v == 2 && meta.salt.length == 24 &&
            meta.salt.all { it.isLetterOrDigit() || it == '+' || it == '/' || it == '=' } &&
            (iterations == null || iterations in 1000..1000000) && VaultRestore.boxOK(meta.verifier)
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

    const val JOURNAL_BAD_KEY = JOURNAL_KEY + "_bad"

    // Only these exact local lock/recovery keys may be restored from a journal.
    private val STATE_KEYS = setOf(
        VaultCrypto.VAULT_META_KEY, VaultCrypto.LEGACY_PIN_KEY, VaultCrypto.ATTEMPTS_KEY,
        VaultRecoveryFlow.KEY_WRAP, VaultRecoveryFlow.KEY_ON
    )

    private data class Prior(val rows: List<Map<String, Any?>>, val state: Map<String, String?>)

    fun hasPendingJournal(store: KeyValueStore): Boolean =
        store.get(JOURNAL_KEY) != null || JOURNAL_KEY in store.keys()

    private fun parsePrior(raw: String?): Prior? {
        val root = raw?.let { runCatching { Json.asObject(Json.parseComplete(it)) }.getOrNull() } ?: return null
        val rawRows = Json.asArray(root["docs"]) ?: return null
        val rows = rawRows.mapNotNull { Json.asObject(it) }
        if (rows.size != rawRows.size) return null
        val version = Json.number(root["v"])?.toInt()
        if (version == 2) {
            val state = Json.asObject(root["state"]) ?: return null
            if (state.keys != STATE_KEYS || state.values.any { it != null && it !is String }) return null
            return Prior(rows, state.mapValues { it.value as String? })
        }
        // Keep compatibility with the existing v1 restore journal, not unknown formats.
        if (version != 1) return null
        val meta = root["meta"]?.let { VaultMeta.from(it) }
        if (root["meta"] != null && meta == null) return null
        val state = if (meta == null) mapOf(
            VaultCrypto.VAULT_META_KEY to null, VaultCrypto.LEGACY_PIN_KEY to null, VaultCrypto.ATTEMPTS_KEY to null
        ) else mapOf(VaultCrypto.VAULT_META_KEY to Json.write(meta.toMap()))
        return Prior(rows, state)
    }

    fun journalIsPermanentlyUnreadable(raw: String?): Boolean = raw != null && parsePrior(raw) == null

    private fun restorePrior(store: KeyValueStore, docs: VaultDocuments, prior: Prior): Boolean = try {
        docs.clear()
        for (row in prior.rows.asReversed()) docs.put(row)
        store.writeDurably(prior.state + (JOURNAL_KEY to null))
    } catch (_: Exception) { false }

    /** A journal survives a process kill and is removed only after all old rows and metadata are durable. */
    @Synchronized
    fun recoverInterruptedRestore(store: KeyValueStore, docs: VaultDocuments): Boolean {
        val raw = store.get(JOURNAL_KEY) ?: return false
        val prior = parsePrior(raw) ?: return false
        val restored = restorePrior(store, docs, prior)
        if (!restored) runCatching { store.writeDurably(mapOf(JOURNAL_KEY to raw)) }
        return restored
    }

    /** No pending journal means ready; unreadable/failed recovery must not expose half-rekeyed rows. */
    @Synchronized
    fun ready(store: KeyValueStore, docs: VaultDocuments): Boolean =
        !hasPendingJournal(store) || recoverInterruptedRestore(store, docs)

    /**
     * Durable rollback journal is written BEFORE any document mutation. Metadata + wrap + journal
     * removal are a single synchronous preference batch after all documents have been stored.
     * A process kill anywhere before that final batch leaves the complete previous state recoverable.
     * Caller holds this object's monitor while preparing the replacement.
     */
    @Synchronized
    internal fun journaledReplace(
        store: KeyValueStore, docs: VaultDocuments, oldRows: List<Map<String, Any?>>,
        rows: List<Map<String, Any?>>, newState: Map<String, String?>
    ): VaultApplyResult {
        if (hasPendingJournal(store) || !STATE_KEYS.containsAll(newState.keys))
            return VaultApplyResult(false, 0, "restore_incomplete")
        val old = Prior(oldRows, STATE_KEYS.associateWith { store.get(it) })
        // A sealed preference that failed to open is not equivalent to a missing value.
        if (old.state.any { (key, value) -> value == null && key in store.keys() })
            return VaultApplyResult(false, 0, "restore_incomplete")
        val raw = Json.write(linkedMapOf("v" to 2, "docs" to old.rows, "state" to old.state))
        try {
            if (!store.writeDurably(mapOf(JOURNAL_KEY to raw))) return VaultApplyResult(false, 0, "restore_failed")
        } catch (_: Exception) { return VaultApplyResult(false, 0, "restore_failed") }
        try {
            docs.clear()
            for (row in rows.asReversed()) docs.put(row)
            if (store.writeDurably(newState + (JOURNAL_KEY to null))) return VaultApplyResult(true, rows.size)
        } catch (_: Exception) { /* keep rollback protection */ }
        // Even if the final preferences commit failed after updating its in-memory map, retain the old journal.
        runCatching { store.writeDurably(mapOf(JOURNAL_KEY to raw)) }
        val restored = restorePrior(store, docs, old)
        if (!restored) runCatching { store.writeDurably(mapOf(JOURNAL_KEY to raw)) }
        return VaultApplyResult(false, 0, if (restored) "restore_failed" else "restore_incomplete")
    }

    /**
     * Applies a downloaded vault payload: structural checks only, no PIN, no
     * decryption. A sealed row is checked the way [VaultRestore.boxOK] checks it;
     * a plain row is refused outright. Anything malformed refuses
     * the whole payload — a half-restored vault is worse than no restore.
     * On success the local meta and documents are replaced wholesale.
     */
    @Synchronized
    fun applyPayload(payload: String, store: KeyValueStore, docs: VaultDocuments): VaultApplyResult {
        val root = runCatching { Json.asObject(Json.parseComplete(payload)) }.getOrNull()
            ?: return VaultApplyResult(false, 0, "bad_payload")
        val version = Json.number(root["v"])?.toInt()
        if (version != 1 && version != 2) return VaultApplyResult(false, 0, "bad_version")
        val meta = root["meta"]?.let { VaultMeta.from(it) }
        if (root["meta"] != null && meta == null) return VaultApplyResult(false, 0, "bad_meta")
        if (meta != null && !metaOK(meta)) return VaultApplyResult(false, 0, "bad_meta")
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
            if (meta == null || !VaultRestore.boxOK(VaultBox.from(enc)) ||
                row.keys.any { it !in setOf("id", "createdAt", "enc") }) {
                return VaultApplyResult(false, 0, "sealed_without_lock")
            }
            checked.add(row)
        }
        // An empty payload (no lock, no documents) is not a vault: refusing it
        // keeps a download from wiping the vault this device already has.
        if (meta == null && checked.isEmpty()) return VaultApplyResult(false, 0, "empty_vault")
        // Never replace the only copy while a previous mutation still needs rollback.
        if (!ready(store, docs)) {
            val raw = store.get(JOURNAL_KEY)
            if (raw == null || !journalIsPermanentlyUnreadable(raw))
                return VaultApplyResult(false, 0, "restore_incomplete")
            // Preserve unreadable legacy journal bytes. Do not silently overwrite them.
            if (!store.writeDurably(mapOf(JOURNAL_BAD_KEY to raw, JOURNAL_KEY to null)))
                return VaultApplyResult(false, 0, "restore_incomplete")
        }
        val oldRows = try {
            docs.list()
        } catch (_: VaultDocumentsUnreadableException) {
            return VaultApplyResult(false, 0, "local_vault_unreadable")
        }
        return journaledReplace(store, docs, oldRows, checked, mapOf(VaultCrypto.VAULT_META_KEY to Json.write(meta!!.toMap())))
    }
}
