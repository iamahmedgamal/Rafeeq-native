package eg.rafeeq.app.transit.bus

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * The station list is the whole picker: one dropped answer used to cost a company its entire list for that
 * visit (runner, 2026-12-16 — GoBus's 22 KB answer dropped once). These tests hold the retry to what it
 * promises: two more tries, no more, and a gate is never retried.
 */
class BusPlacesRetryTest {

    private class ScriptedHttp(private val answers: MutableList<BusHttpResponse?>) : BusHttp {
        var calls = 0
        override suspend fun get(url: String): BusHttpResponse? {
            calls++
            return if (answers.isEmpty()) null else answers.removeAt(0)
        }
    }

    private fun ok(body: String = "[]") = BusHttpResponse(200, body)

    @Test
    fun aDroppedAnswerIsAskedAgainAndTheListSurvives() = runBlocking {
        val http = ScriptedHttp(mutableListOf(null, null, ok()))
        val answer = RetryingBusHttp(http, delaysMs = listOf(0L, 0L)).get("https://example.invalid/places")
        assertEquals(200, answer?.status)
        assertEquals(3, http.calls)
    }

    @Test
    fun twoRetriesIsTheLimit() = runBlocking {
        val http = ScriptedHttp(mutableListOf(null, null, null, null, null))
        val answer = RetryingBusHttp(http, delaysMs = listOf(0L, 0L)).get("https://example.invalid/places")
        assertNull(answer)
        assertEquals(3, http.calls)
    }

    @Test
    fun aFiveHundredIsRetried() = runBlocking {
        val http = ScriptedHttp(mutableListOf(BusHttpResponse(500, ""), ok()))
        val answer = RetryingBusHttp(http, delaysMs = listOf(0L, 0L)).get("https://example.invalid/places")
        assertEquals(200, answer?.status)
        assertEquals(2, http.calls)
    }

    @Test
    fun aGateIsNotRetried() = runBlocking {
        val http = ScriptedHttp(mutableListOf(BusHttpResponse(403, ""), ok()))
        val answer = RetryingBusHttp(http, delaysMs = listOf(0L, 0L)).get("https://example.invalid/places")
        assertEquals(403, answer?.status)
        assertEquals(1, http.calls)
    }
}
