package eg.rafeeq.app.profile

import eg.rafeeq.app.core.AuthUser
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.support.DeviceMeta
import eg.rafeeq.app.support.LocalTicket
import eg.rafeeq.app.support.TicketLoad
import eg.rafeeq.app.support.TicketRules
import eg.rafeeq.app.support.TicketSource
import eg.rafeeq.app.tutorial.PermsGate
import eg.rafeeq.app.tutorial.TourData
import eg.rafeeq.app.vault.VaultCrypto
import eg.rafeeq.app.vault.VaultRestore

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
     *
     * Each entry is the constant its owner declares rather than a copy of the string, for the same reason as the
     * sign-out keep-list: a copied key survives a rename as a name nothing writes, and the real flag goes instead.
     */
    val KEEP: Set<String> = setOf(
        VaultCrypto.VAULT_META_KEY,
        VaultCrypto.LEGACY_PIN_KEY,
        VaultCrypto.ATTEMPTS_KEY,
        VaultRestore.JOURNAL_KEY,
        PermsGate.KEY,
        TourData.KEY,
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

    /** The ticket kind a deletion request carries, so the dashboard can tell it from a support question. */
    const val KIND = "delete_account"

    val REQUEST_TEXT: String =
        "طلب حذف الحساب والبيانات المرتبطة به، اتقدم من التطبيق على الجهاز. " +
            "الحساب المطلوب حذفه هو نفس الحساب اللي بعت الطلب، وده تأكيد إن الطلب جاي من صاحبه."

    /**
     * Writes the request where the dashboard reads it, through the same ticket channel the Pro request uses, so the
     * owner sees one queue rather than two.
     *
     * Returns true only when the source says it sends and the write came back Loaded. A local-only source returns
     * false, because a request saved on the device is a request nobody has seen, and the screen after this must not
     * say otherwise. It must be called while the session still exists: Firestore attributes the ticket to the signed-in
     * uid, so a request written after sign-out cannot be tied to an account at all.
     */
    suspend fun request(source: TicketSource, uid: String?, user: AuthUser?, nowMs: Long, meta: DeviceMeta?): Boolean {
        if (uid.isNullOrBlank()) return false
        val ticket = LocalTicket(
            id = "del-" + nowMs,
            kind = KIND,
            name = user?.name.orEmpty(),
            email = TicketRules.normaliseEmail(user?.email.orEmpty()),
            text = REQUEST_TEXT,
            tsMs = nowMs, updatedMs = nowMs,
            metaJson = meta?.toJson()?.toString().orEmpty(),
            localOnly = !source.sends,
        )
        val outcome = try { source.create(ticket, uid, meta) } catch (e: Exception) { null }
        return source.sends && outcome is TicketLoad.Loaded
    }
}

/** What the app can say after a confirmed request, and nothing it cannot. */
data class DeleteOutcome(val localKeysRemoved: Int, val requestSent: Boolean)
