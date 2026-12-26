package eg.rafeeq.app.core

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pins the rule that a failed sign-out must not wipe the phone (N03, review of 25 Dec).
 *
 * The wipe runs after the account is closed, so it is only allowed when the close reported success AND no identity is
 * left. A close that failed leaves the local copy alone: that is the case where the phone holds the only copy.
 */
class SignOutWipeTest {

    @Test
    fun aClosedSessionWithNoIdentityLeftWipes() {
        assertTrue(SignOutWipe.wipesAfterClose(closed = true, uidAfter = null))
    }

    @Test
    fun aFailedCloseNeverWipes() {
        assertFalse("a close that failed must keep the local copy", SignOutWipe.wipesAfterClose(closed = false, uidAfter = null))
    }

    @Test
    fun aSessionThatStillHasAnIdentityNeverWipes() {
        assertFalse(SignOutWipe.wipesAfterClose(closed = true, uidAfter = "uid-1"))
        assertFalse(SignOutWipe.wipesAfterClose(closed = false, uidAfter = "uid-1"))
    }
}
