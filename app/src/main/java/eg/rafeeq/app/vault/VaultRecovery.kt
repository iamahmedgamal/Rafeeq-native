package eg.rafeeq.app.vault

import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.sync.VaultSync

/**
 * The one action that drops a vault file this device cannot open, so a restore can land on top of it.
 *
 * Everything else in the app refuses to write over an unreadable vault: [FileVaultDocuments.clear] reads
 * first and throws, [VaultSync.applyPayload] answers `local_vault_unreadable` and changes nothing. That is
 * right for every automatic path, and it leaves the person with no way out when the file really is dead and
 * their Drive copy is fine. This is that way out, and it is only ever reached by a confirmed tap: the screen
 * says what is unreadable, that the Drive copy is what brings the vault back, and asks again.
 *
 * The lock (`rfq_vault_v2`: salt, iterations, verifier) is left alone on purpose. It is the PIN's lock, not
 * the documents, it usually survives whatever killed the file, and a restore from Drive brings its own.
 */
object VaultRecovery {

    enum class Result { Wiped, Failed }

    /** Deletes the unreadable documents file and any leftover restore journal. Never touches the lock. */
    fun discardUnreadableVault(store: KeyValueStore, docs: VaultDocuments): Result = try {
        if (!docs.discardUnreadable()) Result.Failed
        else {
            store.remove(VaultSync.JOURNAL_KEY)
            Result.Wiped
        }
    } catch (_: Exception) {
        Result.Failed
    }
}
