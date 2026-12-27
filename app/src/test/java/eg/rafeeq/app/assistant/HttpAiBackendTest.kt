package eg.rafeeq.app.assistant

import eg.rafeeq.app.assistant.ui.HttpAiBackend
import eg.rafeeq.app.core.Http
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The /api/ai client against a capturing fake, so the request shape is checked the way the endpoint reads it
 * (AiAssistant.jsx:88-93): the action, the question, the conversation id, the history as {role,text}, and the bearer
 * token only when there is one.
 */
class HttpAiBackendTest {

    private class Capture(var response: JSONObject? = null) : Http {
        var path: String? = null
        var body: JSONObject? = null
        var headers: Map<String, String> = emptyMap()
        override suspend fun getJson(path: String, headers: Map<String, String>): JSONObject? = null
        override suspend fun postJson(path: String, body: JSONObject, headers: Map<String, String>): JSONObject? {
            this.path = path; this.body = body; this.headers = headers; return response
        }
    }

    @Test fun askSendsTheLegacyShape() = runBlocking {
        val http = Capture(JSONObject().put("answer", "أقرب مترو لرمسيس هو الشهداء.").put("remaining", 7).put("limit", 10))
        val reply = HttpAiBackend(http) { "tok-123" }
            .ask("أقرب مترو لرمسيس", "c-1", listOf("user" to "سؤال", "assistant" to "رد"))
        assertEquals("/api/ai", http.path)
        assertEquals("ask", http.body!!.getString("action"))
        assertEquals("أقرب مترو لرمسيس", http.body!!.getString("question"))
        assertEquals("c-1", http.body!!.getString("conversationId"))
        val history = http.body!!.getJSONArray("history")
        assertEquals(2, history.length())
        assertEquals("user", history.getJSONObject(0).getString("role"))
        assertEquals("رد", history.getJSONObject(1).getString("text"))
        assertEquals("Bearer tok-123", http.headers["Authorization"])
        assertEquals("أقرب مترو لرمسيس هو الشهداء.", reply?.answer)
        assertEquals(7, reply?.remaining)
        assertEquals(10, reply?.limit)
    }

    @Test fun signedOutSendsNoAuthorizationHeader() = runBlocking {
        val http = Capture(JSONObject().put("answer", "x"))
        HttpAiBackend(http) { null }.ask("q", "c", emptyList())
        assertNull(http.headers["Authorization"])
        assertEquals(0, http.body!!.getJSONArray("history").length())
    }

    @Test fun dailyLimitKeepsTheServersReason() = runBlocking {
        val reply = HttpAiBackend(Capture(JSONObject().put("reason", "daily_limit").put("remaining", 0).put("limit", 10))) { null }
            .ask("q", "c", emptyList())
        assertEquals("daily_limit", reply?.reason)
        assertNull(reply?.answer)
        assertEquals(0, reply?.remaining)
    }

    @Test fun aBodyThatIsNotJsonComesBackEmptySoTheGuideAnswers() = runBlocking {
        val reply = HttpAiBackend(Capture(null)) { "t" }.ask("q", "c", emptyList())
        assertTrue("empty reply, not a fake answer", reply?.answer == null && reply?.reason == null && reply?.error == null)
    }

    @Test fun reportAnswerUsesTheServersOk() = runBlocking {
        val http = Capture(JSONObject().put("ok", true))
        assertTrue(HttpAiBackend(http) { "t" }.reportAnswer("wrong", "a".repeat(700)))
        assertEquals("report_answer", http.body!!.getString("action"))
        assertEquals("wrong", http.body!!.getString("reason"))
        assertEquals("the answer is capped at 600 like legacy", 600, http.body!!.getString("answer").length)
    }

    @Test fun reportAnswerIsFalseWhenTheServerDoesNotSayOk() = runBlocking {
        assertFalse(HttpAiBackend(Capture(JSONObject().put("ok", false))) { "t" }.reportAnswer("wrong", "a"))
    }

    @Test fun deletionNeedsAnExplicitFinalPageAndUsesOneCredential() = runBlocking {
        val http = Capture()
        var reads = 0
        val backend = HttpAiBackend(http, signedIn = { true }) { reads++; "value-$reads" }
        http.response = JSONObject().put("ok", true).put("hasMore", false).put("failed", 0)
        assertTrue(backend.deleteConversations())
        assertEquals(1, reads)
        assertEquals("Bearer value-1", http.headers["Authorization"])
        for (response in listOf(JSONObject(), JSONObject().put("ok", true),
            JSONObject().put("ok", true).put("hasMore", true).put("failed", 0),
            JSONObject().put("ok", false).put("hasMore", false).put("failed", 1))) {
            http.response = response
            assertFalse(backend.deleteConversations())
        }
    }

    @Test fun failedTokenRefreshIsNotAGuestDeletion() = runBlocking {
        val http = Capture()
        assertFalse(HttpAiBackend(http, signedIn = { true }) { null }.deleteConversations())
        assertTrue(HttpAiBackend(http) { null }.deleteConversations())
        assertNull(http.path)
    }

    @Test fun deleteConversationsNeedsATokenAndSaysNothingWhenSignedOut() = runBlocking {
        val signedOut = Capture(JSONObject().put("ok", true))
        HttpAiBackend(signedOut) { null }.deleteConversations()
        assertNull("a guest has nothing stored server-side", signedOut.path)

        val signedIn = Capture(JSONObject().put("ok", true))
        HttpAiBackend(signedIn) { "t" }.deleteConversations()
        assertEquals("delete_conversations", signedIn.body!!.getString("action"))
    }
}
