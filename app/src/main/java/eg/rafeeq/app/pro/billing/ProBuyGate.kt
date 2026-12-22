package eg.rafeeq.app.pro.billing

import eg.rafeeq.app.i18n.ProTravelChrome

/**
 * A Play purchase has to be bound to a signed-in account BEFORE Play takes the money (review, 22 Dec).
 *
 * The server records a purchase against a uid, so a signed-out buyer reaches the verification step with nothing to
 * record it on: Play has already charged, the server ack never happens, and Play refunds an unacknowledged purchase
 * after three days. Either way the user paid and did not get Pro. The check therefore runs at the top of every buy
 * path, before the Play sheet opens, and refuses with the same words the verifier uses when it is reached signed out.
 */
object ProBuyGate {

    /** The same two facts the server needs: a uid to bind the purchase to, and an email to answer on. */
    fun signedIn(uid: String?, email: String?): Boolean =
        !uid.isNullOrBlank() && !email.isNullOrBlank()

    /** Refuses the purchase before it starts; the message is the verifier's own, so the wall says one thing. */
    fun requireSignedIn(uid: String?, email: String?) {
        if (!signedIn(uid, email)) throw IllegalStateException(SIGNED_OUT_MESSAGE_AR)
    }

    val SIGNED_OUT_MESSAGE_AR: String
        get() = ProTravelChrome.tr("سجّل الدخول بحساب جوجل الأول عشان نربط اشتراكك بحسابك")
}
