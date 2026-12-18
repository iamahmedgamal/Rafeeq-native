package eg.rafeeq.app.transit

import eg.rafeeq.app.core.AuthState
import eg.rafeeq.app.core.Http
import kotlinx.coroutines.tasks.await
import org.json.JSONObject

/**
 * Pure contract mapping for the suggest-a-line backend, kept separate from the
 * Firestore/HTTP calls so it can be unit-tested without Android.
 *
 * The contract is the legacy one, verbatim (old Rafeeq repo, main):
 * - Read: Firestore `transitRoutes`, `orderBy('createdAt', 'desc')`, capped at
 *   100 (CommunityTransit.jsx ROUTE_LIMIT_MAX; the web pages 30 at a time,
 *   the native card loads the cap in one read like the interface comment says).
 * - Submit: a direct Firestore create on `transitRoutes` (legacy `addDoc` via
 *   addConfirmed), NOT /api/transit. The create rule in firestore.rules is a
 *   `keys().hasOnly([...])` whitelist, so the payload may carry exactly the
 *   whitelisted fields — notably NOT `createdByName`: stamping it today would
 *   make every submit fail the rule. The suggester-name display therefore
 *   lights up only for documents that already carry a name field, until the
 *   rules whitelist grows `createdByName` (see batch manifest, missing setup).
 * - Confirm/report: POST `/api/transit` with the Firebase ID token,
 *   `{action:'vote', routeId}` / `{action:'report', routeId, reason, note,
 *   proposed}` (api/transit.js). Server error strings are shown verbatim.
 */
object TransitWiringLogic {

    /** firestore.rules transitRoutes create whitelist, same order as the rule. */
    val CREATE_KEYS: List<String> = listOf(
        "name", "description", "origin", "destination", "stops", "fare",
        "schedule", "status", "version", "confirmCount", "reportCount",
        "history", "createdBy", "createdAt", "updatedAt", "mode", "provider",
        "serviceClass", "lineNo"
    )

    const val ROUTE_LIMIT = 100

    /** Legacy submit refusal for an anonymous session (CommunityTransit.jsx submitRoute). */
    const val MSG_NEED_GOOGLE_SUBMIT = "سجّل الدخول بحساب جوجل الأول عشان تضيف خط جديد."

    /** Server refusal for anonymous vote/report (api/transit.js, code login_required). */
    const val MSG_NEED_GOOGLE_VOTE = "سجّل الدخول بحساب جوجل عشان تأكد أو تبلّغ عن خط"

    /** Server refusal when no token verifies (api/transit.js). */
    const val MSG_NEED_SIGNIN = "يجب تسجيل الدخول أولاً"

    /**
     * Who may write. Legacy: submit needs a non-anonymous session; the server
     * additionally requires an email for vote/report. A native session with no
     * email is the anonymous case, so one predicate serves all three writes.
     */
    fun canWrite(uid: String?, email: String?): Boolean =
        !uid.isNullOrBlank() && !email.isNullOrBlank()

    /**
     * The Firestore create payload: the draft filtered to the rules whitelist
     * (anything else is dropped, never sent to be rejected), integral doubles
     * written as integers like the legacy payload (version 1, counts 0), and
     * createdBy stamped from the session. The two server timestamps are added
     * by the repository at the boundary, as the draft contract already says.
     */
    fun submitPayload(draft: JMap, uid: String): Map<String, Any?> {
        val out = LinkedHashMap<String, Any?>()
        for (key in CREATE_KEYS) {
            if (key == "createdBy" || key == "createdAt" || key == "updatedAt") continue
            if (draft.containsKey(key)) out[key] = firestoreValue(draft[key])
        }
        out["createdBy"] = uid
        return out
    }

    /** Draft numbers are doubles in JMap; Firestore/rules want the legacy integers. */
    fun firestoreValue(value: Any?): Any? = when (value) {
        is Double -> if (value.isFinite() && value == Math.floor(value)) value.toLong() else value
        is Float -> firestoreValue(value.toDouble())
        is List<*> -> value.map { firestoreValue(it) }
        is Map<*, *> -> value.entries.associate { (k, v) -> k.toString() to firestoreValue(v) }
        else -> value
    }

    /** One read document as the card's JMap: id plus fields, timestamps as epoch millis. */
    fun routeMap(id: String, data: Map<String, Any?>): JMap {
        val out = LinkedHashMap<String, Any?>()
        out["id"] = id
        for ((k, v) in data) out[k] = jsonValue(v)
        return out
    }

    fun jsonValue(value: Any?): Any? = when (value) {
        is com.google.firebase.Timestamp -> value.toDate().time.toDouble()
        is Long -> value.toDouble()
        is Int -> value.toDouble()
        is List<*> -> value.map { jsonValue(it) }
        is Map<*, *> -> value.entries.associate { (k, v) -> k.toString() to jsonValue(v) }
        else -> value
    }

    /**
     * /api/transit answer mapping: `{ok:true}` is success (null); anything else
     * shows the server's `error` verbatim (legacy `data.error || fallback`);
     * a non-JSON/absent answer is the caller's connection fallback.
     */
    fun apiError(answer: JSONObject?, fallback: String): String? {
        if (answer == null) return fallback
        if (answer.optBoolean("ok")) return null
        return answer.optString("error").ifEmpty { fallback }
    }

    fun voteBody(routeId: String): JSONObject =
        JSONObject().put("action", "vote").put("routeId", routeId)

    fun reportBody(routeId: String, reason: String, note: String, proposed: String): JSONObject =
        JSONObject()
            .put("action", "report")
            .put("routeId", routeId)
            .put("reason", reason)
            .put("note", note.trim())
            .put("proposed", proposed.trim())
}

/**
 * The real [TransitCommunityRepository]: Firestore `transitRoutes` for reading
 * and submitting, `/api/transit` for confirm/report — the exact legacy path.
 * Wired by the transit lane whenever the app has a Firebase config; without
 * one the lane passes null and the section shows its honest unavailable state
 * instead of dead controls. [NoBackendTransitCommunityRepository] stays for
 * tests/previews only and is never the production default.
 *
 * Conventions copy the other Firestore repositories: constructor takes the SDK
 * instance plus the app seams, and failures return the legacy message instead
 * of throwing.
 */
class FirestoreTransitCommunityRepository(
    private val firestore: com.google.firebase.firestore.FirebaseFirestore,
    private val auth: AuthState,
    private val http: Http
) : TransitCommunityRepository {

    override suspend fun loadRoutes(): TransitCommunityRepository.RoutesResult = try {
        val snap = firestore.collection("transitRoutes")
            .orderBy("createdAt", com.google.firebase.firestore.Query.Direction.DESCENDING)
            .limit(TransitWiringLogic.ROUTE_LIMIT.toLong())
            .get().await()
        TransitCommunityRepository.RoutesResult(
            snap.documents.map { TransitWiringLogic.routeMap(it.id, it.data ?: emptyMap()) }
        )
    } catch (e: Exception) {
        // Legacy onSnapshot error branch is silent (empty list); the card's
        // error line carries the offline message so the state stays honest.
        TransitCommunityRepository.RoutesResult(
            emptyList(), TransitCommunityRepository.OFFLINE
        )
    }

    override suspend fun submitRoute(draft: JMap): String? {
        val user = auth.user
        if (!TransitWiringLogic.canWrite(user?.uid, user?.email)) {
            return TransitWiringLogic.MSG_NEED_GOOGLE_SUBMIT
        }
        val payload = TransitWiringLogic.submitPayload(draft, user!!.uid) +
            mapOf(
                "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
                "updatedAt" to com.google.firebase.firestore.FieldValue.serverTimestamp()
            )
        return try {
            firestore.collection("transitRoutes").add(payload).await()
            null
        } catch (e: Exception) {
            TransitCommunity.MSG_SAVE_FAILED
        }
    }

    override suspend fun confirm(routeId: String): String? =
        post(TransitWiringLogic.voteBody(routeId), TransitCommunity.MSG_CONFIRM_FAILED)

    override suspend fun report(
        routeId: String, reason: String, note: String, proposed: String
    ): String? = post(
        TransitWiringLogic.reportBody(routeId, reason, note, proposed),
        TransitCommunity.MSG_REPORT_FAILED
    )

    private suspend fun post(body: JSONObject, fallback: String): String? {
        val user = auth.user
        if (!TransitWiringLogic.canWrite(user?.uid, user?.email)) {
            return TransitWiringLogic.MSG_NEED_GOOGLE_VOTE
        }
        val token = auth.idToken() ?: return TransitWiringLogic.MSG_NEED_SIGNIN
        val answer = try {
            http.postJson("/api/transit", body, mapOf("Authorization" to "Bearer $token"))
        } catch (e: Exception) {
            null
        }
        return TransitWiringLogic.apiError(answer, fallback)
    }
}
