package eg.rafeeq.app.sync

import eg.rafeeq.app.expenses.Json
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.vault.VaultBox
import eg.rafeeq.app.vault.VaultDocuments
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
     * Applies a downloaded vault payload: structural checks only, no PIN, no
     * decryption. A sealed row is checked the way [VaultRestore.boxOK] checks it;
     * a plain row must pass [VaultRestore.plainOK]. Anything malformed refuses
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
        val rawDocs = Json.asArray(root["docs"]) ?: return VaultApplyResult(false, 0, "bad_docs")
        val checked = ArrayList<Map<String, Any?>>(rawDocs.size)
        val ids = LinkedHashSet<String>()
        for (raw in rawDocs) {
            val row = Json.asObject(raw) ?: return VaultApplyResult(false, 0, "bad_doc")
            val id = Json.string(row["id"])
            if (id.isNullOrEmpty() || !ids.add(id)) return VaultApplyResult(false, 0, "bad_doc_id")
            if (Json.number(row["createdAt"]) == null) return VaultApplyResult(false, 0, "bad_doc")
            val enc = row["enc"]
            if (enc != null) {
                if (meta == null || !VaultRestore.boxOK(VaultBox.from(enc))) {
                    return VaultApplyResult(false, 0, "sealed_without_lock")
                }
            } else {
                if (!VaultRestore.plainOK(row)) return VaultApplyResult(false, 0, "bad_plain_doc")
            }
            checked.add(row)
        }
        // An empty payload (no lock, no documents) is not a vault: refusing it
        // keeps a download from wiping the vault this device already has.
        if (meta == null && checked.isEmpty()) return VaultApplyResult(false, 0, "empty_vault")
        val lock = VaultLock(store)
        // A payload without a lock carries plain documents only: replace the
        // documents, but never touch the lock this device already has.
        if (meta != null) lock.saveMeta(meta)
        docs.clear()
        for (row in checked) docs.put(row)
        return VaultApplyResult(true, checked.size)
    }
}
