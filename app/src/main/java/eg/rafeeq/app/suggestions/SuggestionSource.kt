package eg.rafeeq.app.suggestions

import android.content.Context
import eg.rafeeq.app.core.AuthState
import eg.rafeeq.app.core.Http
import kotlinx.coroutines.tasks.await
import org.json.JSONArray
import org.json.JSONObject

/**
 * The two writes the queue needs, and the read that shows a person their own rows.
 *
 * A suggestion is written straight to Firestore (`suggestions/{id}`), exactly as the web app writes it: the rules
 * let a signed-in account create one row whose id it fixed itself, and they refuse every update and delete, so a
 * client cannot accept its own suggestion or rewrite the words a reviewer already read. The reviewer's decision,
 * the source behind it and the points it earned are written only by `/api/suggestions`, which is why nothing here
 * writes a status, a decision or a point.
 *
 * A barcode report is the exception: its counter has to be moved by the server, so it goes over HTTP.
 */
interface SuggestionSender {
    enum class Outcome { Sent, Already, SignIn, Failed, Invalid, Pending }

    suspend fun send(draft: SuggestionQueue.Draft): Outcome
}

/** The barcode side: the code, the name the screen was printing, and the build that missed it. */
interface BarcodeMissSender {
    suspend fun report(code: String, name: String?, appVersion: String?): BarcodeMissQueue.Outcome
}

/** One of the person's own rows, as the queue list prints it. */
data class MySuggestion(
    val id: String,
    val type: String,
    val text: String,
    val target: SuggestionQueue.Target,
    val status: String,
    val createdAtMs: Long,
    val points: Int,
)

interface MySuggestionSource {
    suspend fun load(): List<MySuggestion>
}

/**
 * Firestore create. `set` is not merged and not batched: one row, one document id, and the await resolves only
 * after the server has the write, so the screen never says "sent" about a queued local write.
 */
class FirestoreSuggestionSender(
    private val firestore: com.google.firebase.firestore.FirebaseFirestore,
    private val auth: AuthState,
    private val appVersion: String,
    private val nowMs: () -> Long = { System.currentTimeMillis() },
) : SuggestionSender {

    override suspend fun send(draft: SuggestionQueue.Draft): SuggestionSender.Outcome {
        if (SuggestionQueue.problem(draft) != null) return SuggestionSender.Outcome.Invalid
        val user = auth.user
        // The queue belongs to an account: the rules require the row's uid to be the caller's, and the web asks
        // for a signed-in person before writing. An anonymous session hears that plainly.
        if (user == null || user.uid.isBlank() || user.email?.isBlank() != false) return SuggestionSender.Outcome.SignIn

        val text = SuggestionQueue.collapse(draft.text)
        val target = draft.target
        val payload = draft.payload
        val row = mutableMapOf<String, Any>(
            "type" to draft.type,
            "text" to text,
            "target" to mapOf(
                "kind" to target.kind,
                "id" to target.id.take(SuggestionQueue.Limits.TARGET_ID_MAX),
                "label" to target.label.take(SuggestionQueue.Limits.TARGET_LABEL_MAX),
            ),
            "uid" to user.uid,
            "status" to "pending",
            // The server stamps the clock; the device only asks for it (rules: createdAt == request.time).
            "createdAt" to com.google.firebase.firestore.FieldValue.serverTimestamp(),
            "appVersion" to appVersion.take(24),
            "platform" to "android",
            "lang" to "ar",
        )
        if (!payload.isNullOrEmpty()) row["payload"] = payload
        val id = SuggestionQueue.docId(user.uid, draft.type, target, payload, text, nowMs())
        return try {
            // Firestore can keep an offline write pending; never claim success
            // or freeze the form waiting indefinitely for the server.
            val ack = kotlinx.coroutines.withTimeoutOrNull(15_000L) {
                firestore.collection(COLLECTION).document(id).set(row).await()
                true
            }
            if (ack == true) SuggestionSender.Outcome.Sent else SuggestionSender.Outcome.Pending
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // Create-only rules answer PERMISSION_DENIED for a row that is already there - but they answer the same
            // way for an unverified email, an extra field, or a text that is too long, and calling every refusal
            // «already sent» lost the suggestion and the points with it (main, 24 Dec). The document decides: it
            // exists, it is Already; it does not, it is a refusal the person has to see. A read that is itself
            // refused cannot prove the row exists, so it stays Failed rather than claiming a success.
            val denied = (e as? com.google.firebase.firestore.FirebaseFirestoreException)?.code ==
                com.google.firebase.firestore.FirebaseFirestoreException.Code.PERMISSION_DENIED
            if (!denied) {
                SuggestionSender.Outcome.Failed
            } else {
                val exists = try {
                    kotlinx.coroutines.withTimeoutOrNull(5_000L) {
                        firestore.collection(COLLECTION).document(id)
                            .get(com.google.firebase.firestore.Source.SERVER).await().exists()
                    } == true
                } catch (e: kotlinx.coroutines.CancellationException) {
                    throw e
                } catch (_: Exception) {
                    false
                }
                if (exists) SuggestionSender.Outcome.Already else SuggestionSender.Outcome.Failed
            }
        }
    }

    companion object {
        const val COLLECTION = "suggestions"
    }
}

/**
 * `POST /api/suggestions {action:"barcode_miss"}` with the signed-in person's token — the live web call. The
 * endpoint answers the same JSON whether it accepted or refused, so the body says which: `ok` for a counted
 * report, `code` for the two refusals the screen words differently.
 */
class HttpBarcodeMissSender(
    private val http: Http,
    private val auth: AuthState,
) : BarcodeMissSender {

    override suspend fun report(code: String, name: String?, appVersion: String?): BarcodeMissQueue.Outcome {
        if (!BarcodeMissQueue.validCode(code)) return BarcodeMissQueue.Outcome.Failed
        val user = auth.user
        if (user == null || user.uid.isBlank() || user.email?.isBlank() != false) return BarcodeMissQueue.Outcome.SignIn
        val token = auth.idToken()
        if (token.isNullOrBlank()) return BarcodeMissQueue.Outcome.SignIn
        val body = JSONObject()
            .put("action", "barcode_miss")
            .put("gtin", code)
        BarcodeMissQueue.nameFor(name)?.let { body.put("name", it) }
        appVersion?.trim()?.takeIf { it.isNotEmpty() }?.let { body.put("appVersion", it.take(24)) }
        val answer = try {
            http.postJson(PATH, body, mapOf("Authorization" to "Bearer $token"))
        } catch (e: Exception) {
            null
        } ?: return BarcodeMissQueue.Outcome.Failed
        if (answer.optBoolean("ok", false)) return BarcodeMissQueue.Outcome.Sent
        return when (answer.optString("code", "")) {
            "login_required" -> BarcodeMissQueue.Outcome.SignIn
            "rate_limited" -> BarcodeMissQueue.Outcome.RateLimited
            else -> BarcodeMissQueue.Outcome.Failed
        }
    }

    companion object {
        /** The path the first shipped web client calls; the Pages router maps it onto the account function. */
        const val PATH = "/api/suggestions"
    }
}

/** The codes this device already reported, in the sealed file the change report already uses. */
class SentCodeStore(private val prefs: eg.rafeeq.app.storage.SealedPrefs) {

    fun read(): List<String> = runCatching {
        val array = JSONArray(prefs.getString(KEY, "[]"))
        buildList(array.length()) {
            for (i in 0 until array.length()) {
                array.optString(i).takeIf { BarcodeMissQueue.validCode(it) }?.let(::add)
            }
        }
    }.getOrDefault(emptyList())

    fun remember(code: String) {
        if (!BarcodeMissQueue.validCode(code)) return
        prefs.putString(KEY, JSONArray(BarcodeMissQueue.withRemembered(read(), code)).toString())
    }

    companion object {
        const val PREFS = "rafeeq_products"
        const val KEY = "rfq_bc_miss_sent"

        fun of(context: Context): SentCodeStore =
            SentCodeStore(eg.rafeeq.app.storage.SealedPrefs.of(context, PREFS))
    }
}

/**
 * The person's own rows: `suggestions` where `uid` is theirs. The rules allow exactly that read, so no index and
 * no server call are needed; the sort is on the client, as the tickets list does.
 */
class FirestoreMySuggestions(
    private val firestore: com.google.firebase.firestore.FirebaseFirestore,
    private val auth: AuthState,
) : MySuggestionSource {

    override suspend fun load(): List<MySuggestion> {
        val uid = auth.user?.uid?.takeIf { it.isNotBlank() } ?: return emptyList()
        val snap = try {
            // Bounded (main, 20 Dec): a person's own rows, newest first, and the list a person reads is the
            // recent ones. An unbounded query bills every row it returns, every time the sheet opens.
            firestore.collection(FirestoreSuggestionSender.COLLECTION)
                .whereEqualTo("uid", uid)
                .limit(MY_SUGGESTIONS_LIMIT.toLong())
                .get().await()
        } catch (e: Exception) {
            return emptyList()
        }
        return snap.documents.mapNotNull { doc ->
            val data = doc.data ?: return@mapNotNull null
            val target: Map<*, *> = data["target"] as? Map<*, *> ?: emptyMap<String, Any>()
            MySuggestion(
                id = doc.id,
                type = data["type"] as? String ?: "",
                text = data["text"] as? String ?: "",
                target = SuggestionQueue.Target(
                    kind = target["kind"] as? String ?: "",
                    id = target["id"] as? String ?: "",
                    label = target["label"] as? String ?: "",
                ),
                status = data["status"] as? String ?: "pending",
                createdAtMs = (data["createdAt"] as? com.google.firebase.Timestamp)?.toDate()?.time ?: 0L,
                points = ((data["points"] as? Map<*, *>)?.get("awarded") as? Number)?.toInt() ?: 0,
            )
        }.sortedByDescending { it.createdAtMs }
    }

    private companion object {
        /** How many of a person's own suggestions the sheet shows. */
        const val MY_SUGGESTIONS_LIMIT = 50
    }
}
