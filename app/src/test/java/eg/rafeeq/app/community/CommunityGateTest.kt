package eg.rafeeq.app.community

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Community is account-only: Firestore rules allow reading posts/comments
 * only to a signed-in account with an email. The gate must match that
 * exactly, so a guest is shown the sign-in state and no load is attempted.
 */
class CommunityGateTest {

    @Test fun guestCannotRead() {
        assertFalse(CommunityGate.canRead(null))
        assertFalse(CommunityGate.canRead(""))
        assertFalse(CommunityGate.canRead("   "))
    }

    @Test fun signedInAccountWithEmailCanRead() {
        assertTrue(CommunityGate.canRead("user@example.com"))
    }

    @Test fun signInStateWordingIsTheAgreedLine() {
        assertEquals("سجّل دخولك عشان تشوف مشاركات المجتمع وتشارك", CommunityGate.SIGN_IN_TITLE)
        assertEquals("جارٍ تحميل المشاركات...", CommunityGate.LOADING_POSTS)
    }

    @Test fun internalErrorCodesNeverReachTheScreen() {
        val denied = CommunityGate.errorText("permission-denied")
        assertFalse(denied.contains("permission-denied"))
        assertFalse(denied.contains("السبب مش مؤكد"))
        assertTrue(denied.contains("سجّل دخولك"))
        val index = CommunityGate.errorText("failed-precondition")
        assertFalse(index.contains("failed-precondition"))
        assertFalse(index.contains("فهرس"))
    }
}
