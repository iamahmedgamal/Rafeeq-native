package eg.rafeeq.app.vault

import eg.rafeeq.app.expenses.Json
import java.security.MessageDigest
import javax.crypto.SecretKey

/**
 * What a store can be before anyone has opened it.
 *
 * The screen used to ask one question - «is there a v2 meta?» - and answer five different situations with two
 * cards. That is how a vault locked under the old scheme came up as «عيّن رقم سري» and got a second lock on top
 * of documents the first one still owned, and how documents sealed under a key whose meta was gone would have been
 * re-keyed into permanent loss. Each state below has its own answer on the screen, so no card has to guess.
 */
enum class VaultStoreState {
    /** No lock, no documents: the first-run card, unchanged. */
    Fresh,

    /** The old scheme: a hashed PIN in [VaultCrypto.LEGACY_PIN_KEY] and documents in the clear. */
    LegacyLocked,

    /** Documents and no lock at all, so nothing on the device is encrypted. An unencrypted backup import lands here. */
    UnlockedDocuments,

    /** Sealed documents with no meta: the salt and verifier are gone, so no PIN opens these on this device. */
    OrphanedSealed,

    /** A v2 vault. */
    Locked;

    /** States where a PIN can still be adopted without re-keying anything that is already sealed. */
    val canAdopt: Boolean get() = this == Fresh || this == LegacyLocked || this == UnlockedDocuments
}

sealed interface VaultAdopt {
    /** The vault is now a v2 vault: [sealed] rows were encrypted on the way in, and [key] is the open key. */
    data class Adopted(val sealed: Int, val key: SecretKey, val meta: VaultMeta) : VaultAdopt

    /** A v2 vault already exists. Adopting again would re-key documents that are already sealed. */
    object AlreadyLocked : VaultAdopt

    /** The old PIN did not hash to the stored value. The caller owns throttling, as it does for a wrong PIN. */
    object WrongLegacyPin : VaultAdopt

    /** Sealed documents and no meta: a new lock would look like a repair and leave every document unreadable. */
    object KeyMaterialMissing : VaultAdopt
}

object VaultMigration {

    /** The one place that reads a store's state. [docs] is what the document store currently holds, in any order. */
    fun state(meta: VaultMeta?, legacyHash: String?, docs: List<Map<String, Any?>>): VaultStoreState = when {
        meta != null -> VaultStoreState.Locked
        docs.any { it["enc"] != null } -> VaultStoreState.OrphanedSealed
        legacyHash != null -> VaultStoreState.LegacyLocked
        docs.isNotEmpty() -> VaultStoreState.UnlockedDocuments
        else -> VaultStoreState.Fresh
    }

    /**
     * The v1 check: unsalted SHA-256 of the trimmed PIN. Compared as bytes, so a mismatch costs the same whatever
     * the two hashes share at the front.
     */
    fun verifyLegacyPin(pin: String, legacyHash: String?): Boolean {
        val stored = legacyHash?.trim()?.lowercase()?.takeIf { it.isNotEmpty() } ?: return false
        val actual = VaultCrypto.legacyPinHash(pin)
        return MessageDigest.isEqual(actual.toByteArray(Charsets.UTF_8), stored.toByteArray(Charsets.UTF_8))
    }

    /**
     * Encrypts every row that is still in the clear and writes them back in one pass. Returns how many changed.
     *
     * One home for this, because three places need it and each of them written by hand is a place where a vault
     * ends up half plain: adopting a lock, importing a backup that had no lock of its own, and opening a vault that
     * an interrupted adoption left with rows in the clear.
     */
    fun sealPlainRows(key: SecretKey, documents: VaultDocuments): Int {
        val rows = documents.list()
        val sealed = ArrayList<Map<String, Any?>>(rows.size)
        var changed = 0
        for (row in rows) {
            if (row["enc"] != null || Json.string(row["id"]).isNullOrEmpty()) { sealed.add(row); continue }
            sealed.add(VaultCrypto.sealDoc(key, row))
            changed++
        }
        // Nothing to do is the common case on every unlock, and it must not rewrite a store that can be 150 MiB.
        if (changed > 0) documents.replaceAll(sealed)
        return changed
    }

    /**
     * Turns an unlocked store into a v2 vault under [pin]: creates the meta, saves it, then seals what is there.
     *
     * The meta is written first on purpose. Interrupted between the two writes, the vault is locked with rows still
     * in the clear, which the next unlock seals. The other order would leave rows sealed under a key that only ever
     * existed in this process, which loses every document on the device.
     */
    fun adopt(
        pin: String,
        lock: VaultLock,
        documents: VaultDocuments,
        iterations: Int = VaultCrypto.PBKDF2_ITERATIONS
    ): VaultAdopt {
        val legacy = lock.legacyHash()
        when (state(lock.meta(), legacy, documents.list())) {
            VaultStoreState.Locked -> return VaultAdopt.AlreadyLocked
            VaultStoreState.OrphanedSealed -> return VaultAdopt.KeyMaterialMissing
            VaultStoreState.LegacyLocked -> if (!verifyLegacyPin(pin, legacy)) return VaultAdopt.WrongLegacyPin
            else -> Unit
        }
        val created = VaultCrypto.createVaultMeta(pin, iterations)
        lock.saveMeta(created.second)
        val sealed = sealPlainRows(created.first, documents)
        // Two locks over one vault is the state that makes the next person guess which PIN is real, so the old
        // check goes the moment the new one exists.
        lock.saveLegacyHash(null)
        lock.saveAttempts(0, 0)
        return VaultAdopt.Adopted(sealed, created.first, created.second)
    }
}
