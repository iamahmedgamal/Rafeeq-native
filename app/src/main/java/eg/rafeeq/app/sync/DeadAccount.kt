package eg.rafeeq.app.sync

import eg.rafeeq.app.i18n.HomeProfileChrome
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.vault.VaultCrypto
import eg.rafeeq.app.vault.VaultDocuments

/**
 * What a deleted account leaves on this phone - and it leaves everything (main, 28 Dec 2026).
 *
 * The decision: nothing is deleted automatically. The vault is sealed with a PIN only its owner knows, and deleting
 * it cannot be undone; [ERROR_USER_NOT_FOUND] is one signal from an outside service, and it is not enough to destroy
 * something with no replacement. So this object now says what happened and offers the deletion; [wipe] runs only
 * when the person asks for it.
 *
 * That replaces the 27 Dec behaviour, which wiped first and told afterwards («Do it, then say it»). The date that
 * counts is 28 Dec, and the old one is gone from this file rather than left beside it.
 *
 * The signal stays narrow on purpose. Only Firebase Auth answering [ERROR_USER_NOT_FOUND] when it refreshes the
 * token means "this account was deleted". A Firestore read that failed, an offline device, a timeout, a refused
 * token and an empty answer are all "we do not know", and none of them even shows the notice.
 *
 * Signing out is a different path and keeps the vault as well (see [eg.rafeeq.app.core.SessionWipe]).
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

    /**
     * What the person is told (main, 28 Dec 2026): what happened, that nothing was deleted, and the question. It
     * does not promise recovery either way - the documents are still there, and the next sentence is the choice.
     */
    fun notice(): String = HomeProfileChrome.tr("الحساب ده مش موجود على السيرفر. بياناتك على الجهاز لسه موجودة. تحب تمسحها؟")

    /** The label on the one control that deletes, and the one that keeps. */
    fun wipeLabel(): String = HomeProfileChrome.tr("امسح بيانات الخزنة")
    fun keepLabel(): String = HomeProfileChrome.tr("سيبها")

    /** Said after [wipe] actually ran. No promises about recovery: the documents are gone. */
    fun wipedNotice(): String = HomeProfileChrome.tr("اتمسحت مستندات الخزنة من الجهاز ده. مش هينفع ترجع من الجهاز ده تاني.")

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

    /**
     * Say it, then wait for the answer (main, 28 Dec 2026). Nothing is removed here: this returns the question, and
     * the screen shows it with [wipeLabel] and [keepLabel]. The wipe runs only if the person chooses it.
     */
    fun question(): String = notice()
}
