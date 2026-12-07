package eg.rafeeq.app.profile

import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.vault.VaultCrypto

/**
 * What a deletion request can honestly do on the device today.
 *
 * The server action that deletes an account does not exist yet: /api/community authenticates before it dispatches, so
 * an action name cannot even be probed from outside, and the web client carries no delete action at all - the published
 * route is a request by email or the /delete-account page. So the app does the local half and says which half it did:
 * the device's own data goes, the account itself does not, and no screen may present the first as the second.
 */
object AccountDeletion {
    const val PAGE = "https://rafeeq-eg.pages.dev/delete-account"
    const val EMAIL = "rafeeqapp.eg@gmail.com"
    const val SUBJECT = "طلب حذف حساب رفيق"

    /**
     * What the wipe leaves alone, and why each one stays:
     *  - the vault's salt, verifier and attempt counter: the documents on this device are sealed with a PIN only the
     *    owner knows, they are not account data, and deleting the meta would make them unopenable for good;
     *  - the restore journal and the first-run flags, so a person who just asked for deletion is not walked through
     *    onboarding again and a half-finished restore is not corrupted.
     */
    val KEEP: Set<String> = setOf(
        VaultCrypto.VAULT_META_KEY,
        VaultCrypto.LEGACY_PIN_KEY,
        VaultCrypto.ATTEMPTS_KEY,
        "rfq_vault_restore_v1",
        "rfq_perms_done",
        "tour_done",
    )

    /** Removes every key the store holds except [KEEP]. Returns how many went, so the screen can say what happened. */
    fun wipe(store: KeyValueStore): Int {
        var removed = 0
        for (key in store.keys()) {
            if (key in KEEP) continue
            store.remove(key)
            removed++
        }
        return removed
    }

    /** The published route, prefilled: the user sends it from their own mail app, so nothing is sent as them. */
    fun mailto(): String = "mailto:$EMAIL?subject=" + java.net.URLEncoder.encode(SUBJECT, "UTF-8")
}

/** What the app can say after a confirmed request, and nothing it cannot. */
data class DeleteOutcome(val localKeysRemoved: Int, val requestSent: Boolean)
