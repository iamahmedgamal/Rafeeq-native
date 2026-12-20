package eg.rafeeq.app.vault

import eg.rafeeq.app.expenses.Json
import eg.rafeeq.app.storage.KeyValueStore

/**
 * The proof step of a recovery: the person signs in to their Google account again, right now.
 *
 * Why this and not an email code. The app's only sign-in is Google, so a fresh Google sign-in is the strongest
 * proof of account ownership that exists: Google itself asks for the password or a passkey, it costs nothing,
 * and it needs no mail, no server, no authorised domain and no page on the website. An emailed code would prove
 * the same thing more weakly. Firebase's password-reset mail is worse than weak here: following its link offers
 * to set a password on a Google account, which is a new way into the account that nobody asked for.
 *
 * What the proof is worth, said plainly: the recovery copy is sealed under a key derived from the account id
 * (see [VaultRecoveryKey.SOURCE_ACCOUNT]), so anyone who can sign in as the account can open that copy. The
 * Google sign-in gates the app's own flow; it is not a second lock on the data. [VaultRecoveryKey.SOURCE_PHRASE]
 * is the variant where the second key is something only the person holds.
 *
 * What this object owns is the part that must not depend on the network: how often a proof may be attempted,
 * and how many failures close the path for a while.
 */
object VaultRecoveryGate {

    const val MIN_GAP_MS = 30_000L
    const val MAX_ATTEMPTS_PER_HOUR = 10
    const val MAX_FAILS = 5
    const val LOCK_MS = 15 * 60_000L

    const val KEY_LAST = "rfq_vault_recovery_last"
    const val KEY_FAILS = "rfq_vault_recovery_fails"
    const val KEY_LOCK_AT = "rfq_vault_recovery_lock"

    /** The Google re-sign-in. The Android implementation is [GoogleVaultRecoveryProof]; tests use a fake. */
    interface Proof {
        /** False when the build has no Firebase config, so the entry point can stay out entirely. */
        fun available(): Boolean

        /** The address on the signed-in account, for the screen to name. Null when there is no account. */
        fun accountEmail(): String?

        /**
         * Asks Google again and answers whether the same account came back. False for a cancelled picker, a
         * failed sign-in, or a different account than the one this app is signed in as.
         */
        suspend fun prove(): Boolean
    }

    sealed interface Attempt {
        object Allowed : Attempt
        /** [retryInMs] is how long the button stays disabled. */
        data class Later(val retryInMs: Long) : Attempt
        /** No account to prove: a guest cannot recover, because there is nothing to be the owner of. */
        object NoAccount : Attempt
    }

    /** {at, count} in one value: when the last attempt was, and how many were made in the hour ending there. */
    private data class Tries(val at: Long, val count: Int)

    private fun tries(store: KeyValueStore): Tries {
        val map = Json.asObject(Json.parse(store.get(KEY_LAST))) ?: return Tries(0L, 0)
        return Tries(
            Json.number(map["at"])?.toLong() ?: 0L,
            Json.number(map["count"])?.toInt() ?: 0
        )
    }

    fun canAttempt(store: KeyValueStore, hasAccount: Boolean, nowMs: Long): Attempt {
        if (!hasAccount) return Attempt.NoAccount
        val last = tries(store)
        if (last.at <= 0L) return Attempt.Allowed
        val gap = last.at + MIN_GAP_MS - nowMs
        if (gap > 0L) return Attempt.Later(gap)
        if (nowMs - last.at >= 3_600_000L) return Attempt.Allowed
        if (last.count >= MAX_ATTEMPTS_PER_HOUR) return Attempt.Later(last.at + 3_600_000L - nowMs)
        return Attempt.Allowed
    }

    fun noteAttempt(store: KeyValueStore, nowMs: Long) {
        val last = tries(store)
        val count = if (last.at <= 0L || nowMs - last.at >= 3_600_000L) 1 else last.count + 1
        store.set(KEY_LAST, Json.write(linkedMapOf<String, Any?>("at" to nowMs, "count" to count)))
    }

    fun lockRemainingMs(store: KeyValueStore, nowMs: Long): Long {
        val lockAt = store.get(KEY_LOCK_AT)?.toLongOrNull() ?: 0L
        if (lockAt <= 0L) return 0L
        return maxOf(0L, lockAt + LOCK_MS - nowMs)
    }

    /** A failed proof counts. At [MAX_FAILS] the path closes for [LOCK_MS]. */
    fun noteFailedProof(store: KeyValueStore, nowMs: Long) {
        val fails = (store.get(KEY_FAILS)?.toIntOrNull() ?: 0) + 1
        store.set(KEY_FAILS, fails.toString())
        if (fails >= MAX_FAILS) store.set(KEY_LOCK_AT, nowMs.toString())
    }

    fun clearFails(store: KeyValueStore) {
        store.remove(KEY_FAILS)
        store.remove(KEY_LOCK_AT)
    }
}
