package eg.rafeeq.app.core

import eg.rafeeq.app.pro.ProLogic
import eg.rafeeq.app.pro.SubscriptionDoc
import eg.rafeeq.app.pro.SubscriptionStatus
import kotlinx.coroutines.tasks.await

/**
 * The real source behind [Entitlements]: the `subscriptions/{uid}` document the dashboard writes when the owner
 * activates Pro, read through [ProLogic.computeSubscriptionStatus] so the app and the web agree on what "active" means.
 *
 * Nothing here grants anything. The document is the record; this only reads it. A failed read keeps the last answer
 * rather than downgrading a paying user on a dropped signal, and says so by leaving [resolved] where it was.
 */
class FirestoreEntitlements(
    private val firestore: com.google.firebase.firestore.FirebaseFirestore,
    private val auth: com.google.firebase.auth.FirebaseAuth,
    private val clock: () -> Long = { System.currentTimeMillis() },
) : Entitlements {

    @Volatile override var resolved: Boolean = false
        private set
    @Volatile override var pro: Boolean = false
        private set

    /** The whole computed status, so a screen can say the tier and the expiry instead of only "pro". */
    @Volatile var status: SubscriptionStatus? = null
        private set

    override suspend fun refresh(): Boolean {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            resolved = true; pro = false; status = null
            return false
        }
        return try {
            val snap = firestore.collection(COLLECTION).document(uid).get().await()
            val st = ProLogic.computeSubscriptionStatus(snap.data?.let { SubscriptionDocs.from(it) }, clock())
            status = st
            pro = st.isPro
            resolved = true
            pro
        } catch (e: Exception) {
            // Keep what we knew: an unanswered check is not the same as a checked non-subscriber.
            if (!resolved) resolved = true
            pro
        }
    }

    companion object { const val COLLECTION = "subscriptions" }
}

/**
 * The document shape `utils/proLogic.js` expects, with every time reduced to epoch millis. Firestore hands back a
 * Timestamp, the legacy web client a Date; both have to arrive as the same number or the grace window misreads.
 */
object SubscriptionDocs {
    fun from(m: Map<String, Any?>): SubscriptionDoc = SubscriptionDoc(
        tier = m["tier"] as? String,
        status = m["status"] as? String,
        expiresAtMs = ms(m["expiresAt"]),
        graceUntilMs = ms(m["graceUntil"]),
        graceForExpiryMs = ms(m["graceForExpiry"]),
        startsAt = m["startsAt"] as? String,
        packageName = m["packageName"] as? String,
        lastCode = m["lastCode"] as? String,
    )

    private fun ms(v: Any?): Long? = when (v) {
        null -> null
        is Number -> v.toLong()
        is com.google.firebase.Timestamp -> v.toDate().time
        is String -> v.takeIf { it.isNotBlank() }?.let { text ->
            try { java.time.Instant.parse(text).toEpochMilli() } catch (e: Exception) { null }
        }
        else -> null
    }
}
