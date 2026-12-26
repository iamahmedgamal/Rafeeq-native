package eg.rafeeq.app.core

import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.tasks.await

/**
 * The account record the dashboard reads at `users/{uid}`.
 *
 * It existed for the web app only: signing in from the phone wrote nothing but `updatedAt` and `familyMembers`,
 * so the people list had rows with no email, no name and no provider - an account you cannot tell apart from
 * another. What is written here is the same shape the web app writes (src/firebase.js), so a person who uses both
 * has one row either way, and `native` marks which client last touched it.
 *
 * [fields] is pure so a test can pin the shape without a device; [record] is the write.
 */
object UserDoc {

    const val COLLECTION = "users"
    const val PROVIDER_GOOGLE = "google.com"

    /**
     * The document, as written. `firstSeen` is set only by the transaction creating a new record; omission on
     * existing rows preserves their history. `lastSeen` is the server's clock, never the phone's.
     */
    fun fields(
        user: AuthUser,
        provider: String,
        device: String,
        platform: String,
        appVersion: String,
        appBuild: String,
        firstSeen: Any? = null,
        lastSeen: Any? = FieldValue.serverTimestamp(),
    ): Map<String, Any?> = buildMap {
        put("email", (user.email ?: "").lowercase())
        put("name", user.name ?: "")
        put("provider", provider)
        put("device", device.take(160))
        put("platform", platform)
        put("appVersion", appVersion)
        put("appBuild", appBuild)
        put("native", true)
        if (firstSeen != null) put("firstSeen", firstSeen)
        put("lastSeen", lastSeen)
    }

    internal fun firstSeenForWrite(recordExists: Boolean, isoTimestamp: String): String? =
        if (recordExists) null else isoTimestamp

    /**
     * Writes the record with merge, so the fields the web app keeps (push, standalone, lastIp) survive, and the
     * existing `firstSeen` is never overwritten. A failure is silent on purpose: signing in succeeded, and a
     * bookkeeping write is not a reason to tell the person their sign-in failed.
     */
    suspend fun record(
        firestore: FirebaseFirestore,
        user: AuthUser,
        provider: String = PROVIDER_GOOGLE,
        device: String,
        platform: String = "android",
        appVersion: String,
        appBuild: String,
    ) {
        try {
            val ref = firestore.collection(COLLECTION).document(user.uid)
            // Transaction distinguishes a genuinely new row from a read failure and retries concurrent creation.
            // An older row with unknown firstSeen cannot safely be backfilled with today's date.
            try {
                firestore.runTransaction { tx ->
                    val existing = tx.get(ref)
                    // The deployed rule requires an immutable ISO string, not a Firestore Timestamp.
                    val firstSeen = firstSeenForWrite(existing.exists(), java.time.Instant.now().toString())
                    tx.set(ref, fields(user, provider, device, platform, appVersion, appBuild, firstSeen), SetOptions.merge())
                    Unit
                }.await()
            } catch (e: Exception) {
                // A forward-skewed device clock (or failed transaction read) can reject creation with firstSeen.
                // Record identity/lastSeen without inventing a date; merge cannot replace a previously written one.
                ref.set(fields(user, provider, device, platform, appVersion, appBuild), SetOptions.merge()).await()
            }
        } catch (e: Exception) {
            // Bookkeeping only: never turns a good sign-in into a failed one.
        }
    }
}
