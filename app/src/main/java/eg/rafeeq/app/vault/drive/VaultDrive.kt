package eg.rafeeq.app.vault.drive

import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.sync.VaultSync
import eg.rafeeq.app.vault.VaultDocuments
import eg.rafeeq.app.vault.VaultDocumentsUnreadableException

/**
 * The vault's backup lives in the person's own Drive now, not in a Firestore document.
 *
 * Why: the Firestore copy could not hold a vault with photos (1 MiB per document, and the engine refused the
 * upload), and it put the ciphertext in a database the person never sees. Their Drive is theirs, it is visible,
 * it is big enough, and it is deleted with the account if they say so.
 *
 * What travels is exactly what [VaultSync.snapshotPayload] builds: the lock (salt, iterations, encrypted
 * verifier) and the sealed documents, each an `{id, createdAt, enc:{iv, ct}}` row. AES-GCM is unchanged. The PIN
 * and the derived key never leave the device - this file never sees either, only the payload the vault already
 * sealed. A row stored in plain text is not uploaded at all.
 *
 * Scope: `drive.file`, so the app can only see the files it created itself, and nothing else in the account.
 */
interface VaultDrive {
    /** An access token with the drive.file scope, or null when the person has not granted it yet. */
    suspend fun token(): String?
    /** The «Rafiq Vault» folder id, created if it is not there. Null on failure. */
    suspend fun ensureFolder(): String?
    /** The backup file's id and its modified time, or null when there is no backup yet. */
    suspend fun findBackup(): Pair<String, String>?
    /** Writes the payload, creating the file when [fileId] is null. Returns the file id, or null on failure. */
    suspend fun upload(fileId: String?, json: String): String?
    /** The stored payload, or null when it cannot be read. */
    suspend fun download(fileId: String): String?
    /**
     * Removes the backup file and the «Rafiq Vault» folder. Only ever called because the person asked for it:
     * the folder is theirs, and deleting the Rafeeq account does not by itself take their files.
     */
    suspend fun deleteBackup(): Boolean
}

object VaultDriveBackup {

    const val FOLDER_NAME = "Rafiq Vault"
    const val FILE_NAME = "rafiq-vault.json"

    /** When the last successful backup happened, and how many documents it carried. */
    const val KEY_LAST_AT = "rfq_vault_drive_at"
    const val KEY_LAST_DOCS = "rfq_vault_drive_docs"

    sealed class Backup {
        /** No Drive permission yet: the screen asks for it when the person opens the vault. */
        object NeedsSignIn : Backup()
        /** Nothing to send: no lock and no sealed document. Sending nothing would look like a deleted vault. */
        object NothingToBackup : Backup()
        /**
         * The vault holds documents stored readable (a shape older builds wrote). Nothing was uploaded - a
         * filtered copy would overwrite the last good backup - and the person can seal them with the key
         * already in hand, then the backup runs again. A different answer from [Failed]: this one is not
         * about the connection, and «جرّب تاني» would leave them retrying something that cannot work.
         */
        data class Unsealed(val docs: Int) : Backup()
        /**
         * Rows no key can fix: a document with no id, an envelope this build cannot read, or the same id
         * twice. Nothing was uploaded, and the screen names it and offers an export and then a drop - a
         * refusal with no way out is the same dead end as «جرّب تاني».
         */
        data class Damaged(val docs: Int) : Backup()
        object Failed : Backup()
        data class Done(val docs: Int, val at: String) : Backup()
    }

    sealed class Restore {
        object NeedsSignIn : Restore()
        /** No backup in the account's Drive: a real answer, not a failure. */
        object NoBackup : Restore()
        object Failed : Restore()
        /**
         * The backup is fine; the vault file on this device is what cannot be read, so nothing was written.
         * A different answer from [Failed] because the person can act on it: the local file has to go before
         * the Drive copy can land (see [eg.rafeeq.app.vault.VaultRecovery]).
         */
        object LocalUnreadable : Restore()
        data class Done(val docs: Int) : Restore()
    }

    suspend fun backup(drive: VaultDrive, store: KeyValueStore, docs: VaultDocuments, nowMs: Long = System.currentTimeMillis()): Backup {
        if (drive.token() == null) return Backup.NeedsSignIn
        // Corrupt local documents must fail the backup, never upload an
        // apparently empty vault over the person's last good Drive copy.
        val snapshot = (try {
            VaultSync.snapshotPayload(store, docs)
        } catch (_: VaultDocumentsUnreadableException) {
            // A refusal the person can act on is named (seal these, or export and drop these); a refusal
            // that is not about the rows at all stays a plain failure.
            return when (val refused = VaultSync.refusal(store, docs)) {
                is VaultSync.Refusal.Sealable -> Backup.Unsealed(refused.docs)
                is VaultSync.Refusal.Damaged -> Backup.Damaged(refused.docs)
                VaultSync.Refusal.None -> Backup.Failed
            }
        }) ?: return Backup.NothingToBackup
        val folder = drive.ensureFolder() ?: return Backup.Failed
        val existing = drive.findBackup()
        val id = drive.upload(existing?.first, snapshot.payload) ?: return Backup.Failed
        if (id.isEmpty()) return Backup.Failed
        val at = java.time.Instant.ofEpochMilli(nowMs).toString()
        store.set(KEY_LAST_AT, at)
        store.set(KEY_LAST_DOCS, snapshot.docs.toString())
        return Backup.Done(snapshot.docs, at)
    }

    suspend fun restore(drive: VaultDrive, store: KeyValueStore, docs: VaultDocuments): Restore {
        if (drive.token() == null) return Restore.NeedsSignIn
        val found = drive.findBackup() ?: return Restore.NoBackup
        val payload = drive.download(found.first) ?: return Restore.Failed
        val applied = VaultSync.applyPayload(payload, store, docs)
        return when {
            applied.ok -> Restore.Done(applied.docs)
            applied.error == "local_vault_unreadable" -> Restore.LocalUnreadable
            else -> Restore.Failed
        }
    }

    /** The person's answer to «أمسح مجلد Rafiq Vault من درايفك؟». Nothing here deletes without it. */
    suspend fun deleteBackup(drive: VaultDrive, store: KeyValueStore): Boolean {
        val ok = drive.deleteBackup()
        if (ok) {
            store.remove(KEY_LAST_AT)
            store.remove(KEY_LAST_DOCS)
        }
        return ok
    }

    fun lastBackupAt(store: KeyValueStore): String? = store.get(KEY_LAST_AT)

    fun lastBackupDocs(store: KeyValueStore): Int? = store.get(KEY_LAST_DOCS)?.toIntOrNull()
}
