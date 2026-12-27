package eg.rafeeq.app.assistant.ui

import eg.rafeeq.app.assistant.AiReply
import eg.rafeeq.app.core.Http
import org.json.JSONArray
import org.json.JSONObject

/**
 * The live Ask Rafeeq backend: `POST /api/ai` on the same Pages project the web app uses, with the signed-in user's
 * Firebase ID token when there is one and no header when there is not - the endpoint then falls back to a hashed-IP
 * guest key, which is exactly what `AiAssistant.jsx:88-93` sends.
 *
 * The reply keeps the server's vocabulary instead of translating it here: `answer` is the model's text, `reason` is
 * `section_disabled`, `daily_limit` or `no_key`, and `remaining`/`limit` are the daily allowance the sheet shows.
 * Turning those into sentences is [eg.rafeeq.app.assistant.AssistantChat]'s job, where the guide fallback lives.
 *
 * A null body from the seam means the server said something that is not JSON: the reply comes back empty, so the
 * sheet answers from the guide and says so, rather than dressing a local answer up as the model's.
 */
class HttpAiBackend(
    private val http: Http,
    private val signedIn: () -> Boolean = { false },
    private val token: suspend () -> String? = { null },
) : AiBackend {

    private suspend fun call(body: JSONObject): JSONObject? {
        val t = token()
        val headers = if (t.isNullOrBlank()) emptyMap() else mapOf("Authorization" to "Bearer $t")
        return http.postJson(PATH, body, headers)
    }

    override suspend fun ask(question: String, conversationId: String, history: List<Pair<String, String>>): AiReply? {
        val body = JSONObject()
            .put("action", "ask")
            .put("question", question)
            .put("conversationId", conversationId)
            .put("history", JSONArray().also { arr ->
                history.forEach { (role, text) -> arr.put(JSONObject().put("role", role).put("text", text)) }
            })
        val j = call(body) ?: return AiReply()
        return AiReply(
            answer = j.optString("answer").ifEmpty { null },
            reason = j.optString("reason").ifEmpty { null },
            error = j.optString("error").ifEmpty { null },
            remaining = if (j.has("remaining")) j.optInt("remaining") else null,
            limit = if (j.has("limit")) j.optInt("limit") else null,
        )
    }

    /** Legacy clears the stored conversations only when there is a token; a guest has nothing stored server-side. */
    override suspend fun deleteConversations(): Boolean {
        val account = signedIn()
        val credential = token()
        if (credential.isNullOrBlank()) return !account && !signedIn()
        // api/ai.js removes at most 30 per call. Let the user retry a partial page
        // explicitly rather than looping on Firestore or claiming an unconfirmed wipe.
        val j = http.postJson(PATH, JSONObject().put("action", "delete_conversations"),
            mapOf("Authorization" to "Bearer $credential")) ?: return false
        return j.opt("ok") == true && j.opt("hasMore") == false && j.optInt("failed", -1) == 0
    }

    override suspend fun reportAnswer(reason: String, answer: String): Boolean {
        val j = call(JSONObject().put("action", "report_answer").put("reason", reason).put("answer", answer.take(600)))
            ?: return false
        return j.optBoolean("ok", false)
    }

    companion object { const val PATH = "/api/ai" }
}
