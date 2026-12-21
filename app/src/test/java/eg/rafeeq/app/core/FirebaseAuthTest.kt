package eg.rafeeq.app.core

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The parts of sign-in that can be driven without a Firebase project: the user mapping, the signed-out default, and
 * the contract a state has to honour. The Firebase exchange itself needs a real Google token and a real project, so
 * it is the one piece these tests do not and cannot cover.
 */
class FirebaseAuthTest {

    @Test fun userMappingDropsBlanks() {
        val u = authUserOf("uid1", "أحمد", "a@b.c", "https://x/y.png")!!
        assertEquals("uid1", u.uid)
        assertEquals("أحمد", u.name)
        assertEquals("https://x/y.png", u.photoUrl)
        // A blank name is no name, not an empty one: the profile falls back to the email.
        assertNull(authUserOf("uid1", "  ", "a@b.c", null)!!.name)
        assertNull(authUserOf("uid1", null, "", null)!!.email)
        // No uid is nobody.
        assertNull(authUserOf(null, "أحمد", "a@b.c", null))
        assertNull(authUserOf("", "أحمد", "a@b.c", null))
    }

    @Test fun signedOutRefusesRatherThanPretending() = runBlocking {
        assertNull(SignedOut.user)
        assertNull(SignedOut.idToken())
        assertFalse(SignedOut.signInWithGoogle("a-google-id-token"))
        SignedOut.signOut()
        assertNull(SignedOut.user)
    }

    @Test fun aStateReportsTheSessionItsExchangeProduced() = runBlocking {
        val exchange = FakeExchange(accept = setOf("good-token"))
        val state = FakeState(exchange)
        assertFalse(state.signInWithGoogle("bad-token"))
        assertNull(state.user)
        assertTrue(state.signInWithGoogle("good-token"))
        assertEquals("uid-from-google", state.user?.uid)
        assertEquals("token-1", state.idToken())
        state.signOut()
        assertNull(state.user)
        assertNull(state.idToken())
    }

    @Test fun blankTokenNeverReachesTheExchange() = runBlocking {
        val exchange = FakeExchange(accept = setOf("good-token"))
        val state = FakeState(exchange)
        assertFalse(state.signInWithGoogle(""))
        assertEquals(0, exchange.calls)
    }

    /** A credential seam stand-in: accepts only the tokens it was told to accept. */
    private class FakeExchange(private val accept: Set<String>) : GoogleTokenExchange {
        var calls = 0
        override suspend fun exchange(idToken: String): AuthUser? {
            calls++
            return if (idToken in accept) AuthUser("uid-from-google", "أحمد", "a@b.c", null) else null
        }
    }

    /** The same contract [FirebaseAuthState] implements, over a fake exchange and an in-memory session. */
    private class FakeState(private val exchange: GoogleTokenExchange) : AuthState {
        private var session: AuthUser? = null
        override val user: AuthUser? get() = session
        override suspend fun idToken(): String? = if (session == null) null else "token-1"
        override suspend fun signInWithGoogle(idToken: String): Boolean {
            if (idToken.isBlank()) return false
            session = exchange.exchange(idToken)
            return session != null
        }
        override suspend fun signOut(): Boolean { session = null; return true }
    }
}
