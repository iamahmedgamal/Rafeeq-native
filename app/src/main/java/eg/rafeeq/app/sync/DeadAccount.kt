package eg.rafeeq.app.sync

import eg.rafeeq.app.i18n.HomeProfileChrome
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.vault.VaultCrypto
import eg.rafeeq.app.vault.VaultDocuments

/**
 * What a deleted account leaves on this phone.
 *
 * Signing out keeps the vault: the documents are sealed with a PIN only their owner knows, so an accidental
 * sign-out must never destroy them (see [eg.rafeeq.app.core.SessionWipe]). A deleted account is the opposite case.
 * The server says the account no longer exists, so nothing will ever read those documents back, and the next person
 * who signs in on this phone would upload them into their own backup - a dead account's documents surfacing under a
 * live one.
 *
 * The signal is narrow on purpose. Only Firebase Auth answering [ERROR_USER_NOT_FOUND] when it refreshes the token
 * means "this account was deleted". A Firestore read that failed, an offline device, a timeout, a refused token and
 * an empty answer are all "we do not know", and none of them touches the vault. A network that comes and goes must
 * never be able to delete a person's documents.
 */
object DeadAccount {

    /** FirebaseAuthInvalidUserException's error code for a user the server no longer has. */
    const val ERROR_USER_NOT_FOUND = "ERROR_USER_NOT_FOUND"

    /** The one code that may wipe. Everything else, including null, is "not this". */
    fun isDeadAccount(errorCode: String?): Boolean = errorCode == ERROR_USER_NOT_FOUND

    /** The lock itself: salt, verifier, attempts, and the journal a half-finished restore left behind. */
    val META_KEYS: List<String> = listOf(
        VaultCrypto.VAULT_META_KEY,
        VaultCrypto.LEGACY_PIN_KEY,
        VaultCrypto.ATTEMPTS_KEY,
        VaultSync.JOURNAL_KEY,
        VaultSync.JOURNAL_BAD_KEY,
    )

    /** Said before anything is removed. No promises about recovery: the documents are gone. */
    fun notice(): String = HomeProfileChrome.tr("الحساب ده اتمسح من السيرفر، فمستندات الخزنة اللي على الجهاز ده هتتشال. مش هينفع ترجع من الجهاز ده تاني.")

    /** Removes the lock and the documents. Returns how many keys and documents went. */
    fun wipe(store: KeyValueStore, docs: VaultDocuments): Int {
        var removed = 0
        for (key in META_KEYS) {
            if (store.get(key) != null) {
                store.remove(key)
                removed++
            }
        }
        val documents = runCatching { docs.list().size }.getOrDefault(0)
        // clear() refuses a file it cannot read (a wholesale replace must never erase what it could not read), and
        // this is the one action that is allowed to erase it anyway.
        val gone = runCatching { docs.clear(); true }.getOrElse { docs.discardUnreadable() }
        return removed + if (gone) documents else 0
    }

    /** Do it, then say it (main, 27 Dec): the notice goes out once the files are gone, so it never announces an
     *  outcome a failed write could still contradict. Nothing is asked either way - there is nothing left to ask. */
    fun handle(store: KeyValueStore, docs: VaultDocuments, say: (String) -> Unit): Int {
        val removed = wipe(store, docs)
        say(notice())
        return removed
    }
}
