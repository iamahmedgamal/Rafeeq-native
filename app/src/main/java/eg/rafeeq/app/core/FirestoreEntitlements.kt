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

    // One atomic snapshot per account. Never show a previous account's subscription
    // after sign-out or after a late network response for a different account.
    private data class Answer(val uid: String, val document: SubscriptionDoc?)
    @Volatile private var answer: Answer? = null
    private val current: Answer? get() = answer?.takeIf { it.uid == auth.currentUser?.uid }
    override val resolved: Boolean get() = auth.currentUser == null || current != null
    val status: SubscriptionStatus? get() = current?.let { ProLogic.computeSubscriptionStatus(it.document, clock()) }
    override val pro: Boolean get() = status?.isPro == true

    override suspend fun refresh(): Boolean {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            answer = null
            return false
        }
        return try {
            val snap = firestore.collection(COLLECTION).document(uid).get().await()
            if (auth.currentUser?.uid != uid) return false
            val parsed = snap.data?.let { SubscriptionDocs.from(it) }
            val effective = if (parsed == null) null else {
                val merged = LastKnownEntitlement.effective(parsed, LastKnownEntitlement.load(uid))
                // Only a clean read is worth remembering: the fallback must never overwrite the good values it used.
                if (!merged.expiresUnreadable && merged.expiresAtMs != null && parsed.expiresAtMs != null) {
                    LastKnownEntitlement.save(uid, parsed)
                }
                merged
            }
            answer = Answer(uid, effective)
            // Unreadable and nothing remembered: the honest answer is "not known yet", not "free" - resolved stays
            // false so every screen keeps waiting instead of downgrading the account.
            if (parsed?.expiresUnreadable == true && effective?.expiresAtMs == null) {
                answer = null
                return false
            }
            pro
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            // A failed read is UNRESOLVED, not «not Pro» (main, 24 Dec): the old line stored an Answer with a null
            // document, which made `resolved` true and `pro` false - so a paying subscriber on a dropped signal was
            // treated as free by every screen that waits for `resolved`. Keeping the last answer is the same rule
            // the class doc states; with no answer yet, `answer` stays null and `resolved` stays false.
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
        // A field that is present but will not parse is UNKNOWN, not absent (Ahmed, 24 Dec): the old shape made it
        // hasExpiresAt = false, which reads as "free" and would strip Pro from a paying subscriber over one bad
        // write. The caller answers with the last known state and asks the server again.
        expiresUnreadable = m["expiresAt"] != null && ms(m["expiresAt"]) == null,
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
