package eg.rafeeq.app.core

import android.content.Context
import eg.rafeeq.app.pro.SubscriptionDoc

/**
 * The last subscription document this device read cleanly, kept so a single garbled read cannot cost a paying
 * subscriber their Pro (Ahmed, 24 Dec, via main): an `expiresAt` that will not parse is not an expired
 * subscription, it is an unknown one - so the app answers with what it last knew and asks the server again.
 *
 * Device-local only. Nothing here is uploaded, and it is keyed by account so a second account never inherits the
 * first one's answer.
 */
object LastKnownEntitlement {

    private const val FILE = "rafeeq_entitlement_memory"
    @Volatile private var prefs: android.content.SharedPreferences? = null

    fun init(context: Context) {
        prefs = context.applicationContext.getSharedPreferences(FILE, Context.MODE_PRIVATE)
    }

    fun save(uid: String, doc: SubscriptionDoc?) {
        val p = prefs ?: return
        if (uid.isBlank()) return
        if (doc == null || doc.expiresAtMs == null) return
        p.edit()
            .putLong(key(uid, "exp"), doc.expiresAtMs)
            .putLong(key(uid, "grace"), doc.graceUntilMs ?: -1L)
            .putLong(key(uid, "graceFor"), doc.graceForExpiryMs ?: -1L)
            .apply()
    }

    fun load(uid: String): SubscriptionDoc? {
        val p = prefs ?: return null
        if (uid.isBlank() || !p.contains(key(uid, "exp"))) return null
        val exp = p.getLong(key(uid, "exp"), -1L).takeIf { it > 0 } ?: return null
        return SubscriptionDoc(
            expiresAtMs = exp,
            graceUntilMs = p.getLong(key(uid, "grace"), -1L).takeIf { it > 0 },
            graceForExpiryMs = p.getLong(key(uid, "graceFor"), -1L).takeIf { it > 0 },
        )
    }

    /**
     * The document to answer with when this read's expiry could not be parsed: the values the device last knew,
     * laid over the fields this read did understand. Pure, so the rule is tested without Firebase.
     */
    fun effective(parsed: SubscriptionDoc, lastKnown: SubscriptionDoc?): SubscriptionDoc {
        if (!parsed.expiresUnreadable || lastKnown?.expiresAtMs == null) return parsed
        return parsed.copy(
            expiresAtMs = lastKnown.expiresAtMs,
            graceUntilMs = lastKnown.graceUntilMs,
            graceForExpiryMs = lastKnown.graceForExpiryMs,
            hasExpiresAt = true,
            expiresUnreadable = false,
        )
    }

    private fun key(uid: String, field: String) = "$uid:$field"
}
