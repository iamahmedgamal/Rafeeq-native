package eg.rafeeq.app.vault

import eg.rafeeq.app.storage.KeyValueStore
import javax.crypto.SecretKey

/**
 * Turning the vault lock on, in one place.
 *
 * Creating the lock used to be three lines inside the screen: make the key, save the meta, clear the attempt
 * counter. Recovery then had nothing to open, because [VaultRecoveryFlow.prepare], the only call that writes a
 * recovery wrap, was never made outside the tests: `canRecover` was false for every person, the «نسيت الرقم
 * السري؟» button never appeared, and the screen still promised recovery in words (Ahmed, 21 Dec: a person's
 * Drive already holds their own documents, so locking them out of their papers protects nobody).
 *
 * Enrollment is part of creating the lock now, not a second step a screen has to remember.
 */
object VaultSetup {

    data class Created(val key: SecretKey, val meta: VaultMeta)

    fun create(store: KeyValueStore, pin: String, uid: String?): Created {
        val (key, meta) = VaultCrypto.createVaultMeta(pin)
        val lock = VaultLock(store)
        lock.saveMeta(meta)
        lock.saveAttempts(0, 0)
        VaultRecoveryFlow.enroll(store, key, uid)
        return Created(key, meta)
    }
}
