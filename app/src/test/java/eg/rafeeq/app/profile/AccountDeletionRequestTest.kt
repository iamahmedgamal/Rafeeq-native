package eg.rafeeq.app.profile

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** The two states Play cares about: sent with token, or honestly not sent. */
class AccountDeletionRequestTest {

    @Test fun sendsDeleteAccountWithAuthorization() = runBlocking {
        var seenPath = ""
        var seenAction = ""
        var seenHeaders: Map<String, String> = emptyMap()
        val sent = AccountDeletionRequest.send(
            token = { "tok123" },
            post = { path, action, headers ->
                seenPath = path; seenAction = action; seenHeaders = headers; true
            },
        )
        assertTrue(sent)
        assertEquals("/api/account", seenPath)
        // The queue replaced the immediate delete: the app asks for a request the owner can cancel for 7 days.
        assertEquals("request_deletion", seenAction)
        assertEquals("Bearer tok123", seenHeaders["Authorization"])
        assertTrue("a recorded request says when it runs and that it can be cancelled",
            AccountDeletionRequest.outcomeTextAr(sent).contains("هيتنفذ بعد 7 أيام"))
    }

    @Test fun failureSaysNotSentNeverClaimsSuccess() = runBlocking {
        val sent = AccountDeletionRequest.send(
            token = { "tok123" },
            post = { _, _, _ -> false },
        )
        assertFalse(sent)
        val text = AccountDeletionRequest.outcomeTextAr(sent)
        // The failure must never read as a success, and must say the account is untouched.
        assertTrue("a failure says the request was not recorded", text.contains("ما اتسجلش"))
        assertFalse("a failure never says the request is on its way", text.contains("هيتنفذ"))
        assertTrue("a failure says the account is as it was", text.contains("حسابك زي ما هو"))
    }

    @Test fun exceptionAndMissingTokenAreNotSent() = runBlocking {
        assertFalse(
            AccountDeletionRequest.send(token = { "tok123" }, post = { _, _, _ -> throw RuntimeException("offline") }),
        )
        var called = false
        assertFalse(
            AccountDeletionRequest.send(token = { null }, post = { _, _, _ -> called = true; true }),
        )
        assertFalse(called)
    }
}
