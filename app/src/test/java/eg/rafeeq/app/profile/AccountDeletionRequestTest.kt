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
        assertEquals("delete_account", seenAction)
        assertEquals("Bearer tok123", seenHeaders["Authorization"])
        assertTrue(AccountDeletionRequest.outcomeTextAr(sent).contains("اتبعت للسيرفر"))
    }

    @Test fun failureSaysNotSentNeverClaimsSuccess() = runBlocking {
        val sent = AccountDeletionRequest.send(
            token = { "tok123" },
            post = { _, _, _ -> false },
        )
        assertFalse(sent)
        assertTrue(AccountDeletionRequest.outcomeTextAr(sent).contains("ما وصلوش"))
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
