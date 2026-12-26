package eg.rafeeq.app.support

import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import eg.rafeeq.app.util.FailureText
import kotlinx.coroutines.tasks.await

/**
 * The seam over Firestore: the shape legacy used (a `tickets` collection owned by `uid`, each with a `thread`
 * subcollection), written through the SDK that main ruled for at 16:34.
 *
 * The translation to and from documents lives in [TicketDoc] and is tested there. What this class adds is the
 * calls, which nothing on this machine can exercise without a signed-in account and a live project, so it is
 * compile-verified and mapping-verified, not run-verified. Do not describe it as tested against the database.
 */
class FirestoreTicketSource(
    private val firestore: FirebaseFirestore,
    private val auth: FirebaseAuth
) : TicketSource {

    override val sends: Boolean = true

    override suspend fun load(): TicketLoad {
        val uid = auth.currentUser?.uid ?: return TicketLoad.Failed(TicketRules.SIGNED_OUT)
        return try {
            // Legacy queries by owner and sorts on the client (App.jsx:789-790), so no index is required.
            // Bounded (main, 20 Dec): the list a person reads is the recent tickets, and an unbounded query bills
            // every document it returns each time the screen opens.
            // Newest first, then the limit (main, 24 Dec): without an order the limit took an arbitrary page and
            // the ticket a person just opened could be missing. `updatedAt` is the field TicketDoc writes.
            // Ordered query first; if the project has no composite index (uid + updatedAt) Firestore answers
            // FAILED_PRECONDITION, and the unordered page is still better than a list that will not load.
            val base = firestore.collection(TicketDoc.COLLECTION).whereEqualTo("uid", uid)
            val snap = runCatching {
                base.orderBy("updatedAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
                    .limit(TICKETS_LIMIT.toLong()).get().await()
            }.getOrElse { base.limit(TICKETS_LIMIT.toLong()).get().await() }
            val items = snap.documents.map { TicketDoc.toTicket(it.id, it.data.orEmpty()) }
                .sortedByDescending { maxOf(it.updatedMs, it.tsMs) }
            TicketLoad.Loaded(items)
        } catch (e: Exception) { TicketLoad.Failed(FailureText.failureText(e, "ar", TicketStore.LOAD_ERROR)) }
    }

    override suspend fun create(ticket: LocalTicket, uid: String?, meta: DeviceMeta?): TicketLoad {
        val owner = uid ?: auth.currentUser?.uid ?: return TicketLoad.Failed(TicketRules.SIGNED_OUT)
        return try {
            val doc = TicketDoc.from(ticket, owner, meta).toMutableMap()
            // The one pair that is not copied: the server stamps these, not the device clock.
            doc["ts"] = FieldValue.serverTimestamp()
            doc["updatedAt"] = FieldValue.serverTimestamp()
            firestore.collection(TicketDoc.COLLECTION).add(doc).await()
            load()
        } catch (e: Exception) { TicketLoad.Failed(FailureText.failureText(e, "ar", TicketStore.LOAD_ERROR)) }
    }

    override suspend fun reply(ticketId: String, text: String, nowMs: Long): TicketLoad {
        if (auth.currentUser?.uid == null) return TicketLoad.Failed(TicketRules.SIGNED_OUT)
        if (text.isBlank()) return load()
        return try {
            val ref = firestore.collection(TicketDoc.COLLECTION).document(ticketId)
            val msg = TicketDoc.threadMessage("user", text.trim(), nowMs).toMutableMap()
            msg["ts"] = FieldValue.serverTimestamp()
            // Both writes go together, as legacy's writeBatch does (App.jsx:856-859): a message without the
            // ticket coming back to open would sit in a thread nobody is told to read.
            val batch = firestore.batch()
            batch.set(ref.collection(TicketDoc.THREAD).document(), msg)
            batch.update(ref, mapOf("status" to "open", "lastBy" to "user", "updatedAt" to FieldValue.serverTimestamp()))
            batch.commit().await()
            load()
        } catch (e: Exception) { TicketLoad.Failed(FailureText.failureText(e, "ar", TicketStore.LOAD_ERROR)) }
    }

    private companion object {
        /** How many of a person's tickets the list loads. */
        const val TICKETS_LIMIT = 50
    }
}
