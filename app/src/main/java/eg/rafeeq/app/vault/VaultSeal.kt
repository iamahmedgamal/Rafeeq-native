package eg.rafeeq.app.vault

import eg.rafeeq.app.expenses.Json
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.sync.VaultSync
import javax.crypto.SecretKey

/**
 * Sealing the documents a vault still holds readable.
 *
 * The app writes every document sealed: the import seals on the way in (17 Dec 2026) and the editor seals on
 * save. A vault carried over from an older build can still hold a row with no `enc`, and the Drive backup
 * refuses that vault instead of uploading a filtered copy. The screen names that reason next to the backup
 * button, and this is the step it offers: seal the readable rows with the key already in hand, then the
 * backup runs again.
 *
 * Nothing is dropped. [VaultCrypto.sealDoc] moves every field but the id and the date inside the ciphertext,
 * including fields this build does not know about, so the document reads back exactly as it did.
 */
object VaultSeal {

    /**
     * Seals every readable document in place and answers how many were sealed.
     *
     * Writes nothing and answers 0 when the documents cannot be read, a rekey/restore journal is still
     * pending, or [key] is not the key this vault's lock was made with: sealing under a key the lock does
     * not open would hide the documents from the person who owns them.
     */
    fun unsealed(store: KeyValueStore, docs: VaultDocuments, key: SecretKey): Int = synchronized(VaultSync) {
        if (VaultSync.hasPendingJournal(store)) return 0
        val meta = VaultLock(store).meta() ?: return 0
        if (!VaultCrypto.checkKey(key, meta)) return 0
        val rows = try {
            docs.list()
        } catch (_: Exception) {
            return 0
        }
        var sealed = 0
        for (row in rows) {
            if (row["enc"] != null) continue
            // A row with no id cannot be sealed into an envelope the vault can read back.
            if (Json.string(row["id"]).isNullOrBlank()) continue
            try {
                docs.put(VaultCrypto.sealDoc(key, row))
            } catch (_: Exception) {
                return sealed
            }
            sealed++
        }
        sealed
    }
}
