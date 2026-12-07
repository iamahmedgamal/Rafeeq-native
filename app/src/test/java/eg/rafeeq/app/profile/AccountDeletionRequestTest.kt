package eg.rafeeq.app.profile

import eg.rafeeq.app.core.AuthUser
import eg.rafeeq.app.support.DeviceMeta
import eg.rafeeq.app.support.LocalTicket
import eg.rafeeq.app.support.TicketLoad
import eg.rafeeq.app.support.TicketSource
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A deletion request counts as sent only when a source that actually sends took it. Everything else reports false, so
 * the screen after it cannot tell someone the team has their request when the request is still on their phone.
 */
class AccountDeletionRequestTest {

    private val user = AuthUser(uid = "uid-1", name = "أحمد", email = "A@B.COM", photoUrl = null)

    private class FakeSource(override val sends: Boolean, private val fails: Boolean = false) : TicketSource {
        var written: LocalTicket? = null
        var calls = 0
        override suspend fun load(): TicketLoad = TicketLoad.Loaded(emptyList())
        override suspend fun create(ticket: LocalTicket, uid: String?, meta: DeviceMeta?): TicketLoad {
            calls++
            written = ticket
            return if (fails) TicketLoad.Failed("boom") else TicketLoad.Loaded(listOf(ticket))
        }
        override suspend fun reply(ticketId: String, text: String, nowMs: Long): TicketLoad = load()
    }

    @Test fun aSendingSourceTakesTheRequestAndSaysSo() = runBlocking {
        val src = FakeSource(sends = true)
        assertTrue(AccountDeletion.request(src, "uid-1", user, 1_000L, null))
        val t = src.written!!
        assertEquals(AccountDeletion.KIND, t.kind)
        assertEquals("a@b.com", t.email)
        assertFalse("a request that was sent is not local-only", t.localOnly)
        assertEquals(AccountDeletion.REQUEST_TEXT, t.text)
    }

    @Test fun aLocalOnlySourceNeverClaimsTheRequestWasSent() = runBlocking {
        val src = FakeSource(sends = false)
        assertFalse(AccountDeletion.request(src, "uid-1", user, 1_000L, null))
        assertTrue("the request is still saved on the device", src.written != null)
    }

    @Test fun aFailedWriteIsNotASentRequest() = runBlocking {
        assertFalse(AccountDeletion.request(FakeSource(sends = true, fails = true), "uid-1", user, 1_000L, null))
    }

    @Test fun noSessionMeansNothingIsWrittenAtAll() = runBlocking {
        val src = FakeSource(sends = true)
        assertFalse(AccountDeletion.request(src, null, null, 1_000L, null))
        assertFalse(AccountDeletion.request(src, "   ", user, 1_000L, null))
        assertEquals(0, src.calls)
        assertNull(src.written)
    }
}
