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

    /**
     * One small document that says when each sync document last changed, or null when it cannot be read.
     * A pass reads this once instead of reading every document, so the saving is [SyncDocs.ALL].size reads per pass -
     * the list's own size, not a number typed here: this comment said "nine" for a day after the list became seven.
     * Null means "no index" - the pass then reads every document once, exactly as before, and writes the index at the
     * end.
     */
    suspend fun meta(expectedUid: String): Map<String, Long>? = null

    /**
     * Records the stamps of every document this pass touched, as one write. The index is an envelope like every
     * other document - `{v, updatedAt, payload}` - with the id-to-millis map as its payload string, so the
     * deployed Firestore rule accepts it without a special case and neither build has to know a second shape.
     */
    suspend fun writeMeta(stamps: Map<String, Long>, expectedUid: String): Boolean = false
}

/** No backend: signed out, or a build without google-services.json. Everything no-ops. */
object NoSyncBackend : SyncBackend {
    override val available: Boolean = false
    override val currentUid: String? = null
    override suspend fun download(docId: String, expectedUid: String): SyncEnvelope? = null
    override suspend fun upload(docId: String, envelope: SyncEnvelope, expectedUid: String): Boolean = false
    override suspend fun meta(expectedUid: String): Map<String, Long>? = null
    override suspend fun writeMeta(stamps: Map<String, Long>, expectedUid: String): Boolean = false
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

    private fun metaRef(uid: String) =
        firestore.collection("users").document(uid)
            .collection(SyncDocs.COLLECTION).document(SyncDocs.META)

    override suspend fun meta(expectedUid: String): Map<String, Long>? {
        val uid = currentUid?.takeIf { it == expectedUid } ?: return null
        return try {
            val snap = metaRef(uid).get().await()
            if (!snap.exists()) return null
            // The index carries the same envelope as every other document; the map is its payload string.
            val text = snap.getString("payload") ?: return null
            val root = eg.rafeeq.app.expenses.Json.asObject(eg.rafeeq.app.expenses.Json.parse(text)) ?: return null
            SyncDocs.ALL.mapNotNull { id ->
                eg.rafeeq.app.expenses.Json.number(root[id])?.let { id to it.toLong() }
            }.toMap()
        } catch (e: Exception) {
            null
        }
    }

    override suspend fun writeMeta(stamps: Map<String, Long>, expectedUid: String): Boolean {
        val uid = currentUid?.takeIf { it == expectedUid } ?: return false
        return try {
            val payload = eg.rafeeq.app.expenses.Json.write(LinkedHashMap<String, Any?>(stamps))
            metaRef(uid).set(
                mapOf(
                    "v" to SyncDocs.SCHEMA_VERSION,
                    "updatedAt" to System.currentTimeMillis(),
                    "payload" to payload
                )
            ).await()
            true
        } catch (e: Exception) {
            false
        }
    }

    /**
     * The document as the account holds it, or null when it does not exist. A read that fails throws instead of
     * returning null: "absent" and "could not read" must never look the same to a caller that is about to write.
     */
    /**
     * The document as the account holds it, or null when it does not exist. A read that fails throws instead of
     * returning null: a caller about to write must be able to tell "nothing there yet" from "could not read", because
     * writing over a document it could not read is how the other device's keys disappear.
     */
    override suspend fun download(docId: String, expectedUid: String): SyncEnvelope? {
        val uid = currentUid?.takeIf { it == expectedUid } ?: return null
        val snap = docRef(uid, docId).get().await()
        if (!snap.exists()) return null
        val version = snap.getLong("v")?.toInt() ?: return null
        val updatedAt = snap.getLong("updatedAt") ?: return null
        val payload = snap.getString("payload") ?: return null
        return SyncEnvelope(schemaVersion = version, updatedAt = updatedAt, payload = payload)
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
