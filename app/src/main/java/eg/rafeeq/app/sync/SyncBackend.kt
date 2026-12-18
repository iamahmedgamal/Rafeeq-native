package eg.rafeeq.app.sync

import kotlinx.coroutines.tasks.await

/**
 * The Firestore side of sync. The engine only talks to this interface, so a build
 * without a Firebase config ([NoSyncBackend]) and a test double both stay compilable.
 *
 * Conventions copy [eg.rafeeq.app.community.FirestoreCommunityRepository] and
 * [eg.rafeeq.app.core.FirestoreEntitlements]: the constructor takes
 * (FirebaseFirestore, FirebaseAuth), the uid comes from `auth.currentUser?.uid`,
 * and every failure returns null/false instead of throwing — a failed sync is not a
 * crash, it is a retry on the next launch.
 */
interface SyncBackend {
    /** False when there is no backend at all (signed out, or no Firebase config). */
    val available: Boolean

    /** Confirmed signed-in uid right now, or null. Never write without one. */
    val currentUid: String?

    /** The stored envelope for [docId], or null when there is none / it cannot be read.
     *  [expectedUid] pins the operation to the account the pass started under:
     *  if the signed-in account changed since, this returns null/false instead
     *  of touching the other account's documents. */
    suspend fun download(docId: String, expectedUid: String): SyncEnvelope?

    /** Stores [envelope] whole under [expectedUid] only. False when it could not. */
    suspend fun upload(docId: String, envelope: SyncEnvelope, expectedUid: String): Boolean
}

/** No backend: signed out, or a build without google-services.json. Everything no-ops. */
object NoSyncBackend : SyncBackend {
    override val available: Boolean = false
    override val currentUid: String? = null
    override suspend fun download(docId: String, expectedUid: String): SyncEnvelope? = null
    override suspend fun upload(docId: String, envelope: SyncEnvelope, expectedUid: String): Boolean = false
}

class FirestoreSyncBackend(
    private val firestore: com.google.firebase.firestore.FirebaseFirestore,
    private val auth: com.google.firebase.auth.FirebaseAuth
) : SyncBackend {

    override val currentUid: String?
        get() = try {
            // A guest/anonymous session is not an account: user data written under
            // its uid would be stranded (or leak across guests), so it never syncs.
            auth.currentUser?.takeIf { !it.isAnonymous }?.uid?.takeIf { it.isNotBlank() }
        } catch (e: Exception) {
            null
        }

    override val available: Boolean
        get() = currentUid != null

    private fun docRef(uid: String, docId: String) =
        firestore.collection("users").document(uid)
            .collection(SyncDocs.COLLECTION).document(docId)

    override suspend fun download(docId: String, expectedUid: String): SyncEnvelope? {
        val uid = currentUid?.takeIf { it == expectedUid } ?: return null
        return try {
            val snap = docRef(uid, docId).get().await()
            if (!snap.exists()) return null
            val version = snap.getLong("v")?.toInt() ?: return null
            val updatedAt = snap.getLong("updatedAt") ?: return null
            val payload = snap.getString("payload") ?: return null
            SyncEnvelope(schemaVersion = version, updatedAt = updatedAt, payload = payload)
        } catch (e: Exception) {
            null
        }
    }

    override suspend fun upload(docId: String, envelope: SyncEnvelope, expectedUid: String): Boolean {
        val uid = currentUid?.takeIf { it == expectedUid } ?: return false
        if (envelope.payload.length > SyncDocs.MAX_PAYLOAD_CHARS) return false
        return try {
            docRef(uid, docId).set(
                mapOf(
                    "v" to envelope.schemaVersion,
                    "updatedAt" to envelope.updatedAt,
                    "payload" to envelope.payload
                )
            ).await()
            true
        } catch (e: Exception) {
            false
        }
    }
}
