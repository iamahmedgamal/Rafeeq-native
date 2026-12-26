package eg.rafeeq.app.core

import eg.rafeeq.app.pro.ProLogic
import eg.rafeeq.app.pro.SubscriptionDoc
import eg.rafeeq.app.pro.SubscriptionStatus
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update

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
    private val current: Answer? get() = answer?.takeIf { EntitlementOwner.matches(it.uid, auth.currentUser?.uid) }
    private val revision = MutableStateFlow(0L)
    val changes: StateFlow<Long> = revision
    private fun publish(next: Answer?) {
        answer = next
        revision.update { it + 1 }
    }

    /** One foreground account document observer for the activity, not one per feature screen. */
    fun observe(): AutoCloseable {
        var watchedUid: String? = null
        var registration: com.google.firebase.firestore.ListenerRegistration? = null
        var closed = false
        val listener = com.google.firebase.auth.FirebaseAuth.AuthStateListener { firebase ->
            val uid = firebase.currentUser?.uid
            if (closed || uid == watchedUid && registration != null) return@AuthStateListener
            registration?.remove()
            registration = null
            watchedUid = uid
            if (!EntitlementOwner.matches(answer?.uid, uid)) publish(null)
            else revision.update { it + 1 }
            if (!uid.isNullOrBlank()) {
                registration = firestore.collection(COLLECTION).document(uid).addSnapshotListener(com.google.firebase.firestore.MetadataChanges.INCLUDE) { snapshot, error ->
                    if (closed || !EntitlementOwner.matches(uid, watchedUid) || !EntitlementOwner.matches(uid, auth.currentUser?.uid)) return@addSnapshotListener
                    // A listener failure is unknown, not a new Free grant. Keep the last answer.
                    if (error == null && snapshot != null &&
                        (snapshot.exists() || !snapshot.metadata.isFromCache)) accept(uid, snapshot.data)
                }
            }
        }
        auth.addAuthStateListener(listener)
        return AutoCloseable {
            closed = true
            registration?.remove()
            auth.removeAuthStateListener(listener)
        }
    }
    override val resolved: Boolean get() = auth.currentUser == null || current != null
    val status: SubscriptionStatus? get() = current?.let { ProLogic.computeSubscriptionStatus(it.document, clock()) }
    override val pro: Boolean get() = status?.isPro == true

    override suspend fun refresh(): Boolean {
        val uid = auth.currentUser?.uid
        if (uid.isNullOrBlank()) {
            publish(null)
            return false
        }
        return try {
            val snap = firestore.collection(COLLECTION).document(uid).get().await()
            if (auth.currentUser?.uid != uid) return false
            accept(uid, snap.data)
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

    private fun accept(uid: String, data: Map<String, Any?>?) {
        if (!EntitlementOwner.matches(uid, auth.currentUser?.uid)) return
        val parsed = data?.let { SubscriptionDocs.from(it) }
        val effective = if (parsed == null) null else {
            val merged = LastKnownEntitlement.effective(parsed, LastKnownEntitlement.load(uid))
            // Only a clean read is worth remembering: the fallback must never overwrite the good values it used.
            if (!merged.expiresUnreadable && merged.expiresAtMs != null && parsed.expiresAtMs != null) {
                LastKnownEntitlement.save(uid, parsed)
            }
            merged
        }
        // Unreadable and nothing remembered is unknown; publish exactly one coherent answer.
        publish(if (parsed?.expiresUnreadable == true && effective?.expiresAtMs == null) null else Answer(uid, effective))
    }

    companion object { const val COLLECTION = "subscriptions" }
}

/** A grant belongs only to the live signed-in owner, including when a late callback arrives after logout. */
object EntitlementOwner {
    fun matches(answerUid: String?, currentUid: String?): Boolean =
        !answerUid.isNullOrBlank() && answerUid == currentUid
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
