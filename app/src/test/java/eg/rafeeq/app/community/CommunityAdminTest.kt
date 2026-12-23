package eg.rafeeq.app.community

import eg.rafeeq.app.core.AuthUser
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The admin gate is the interface only, but a wrong answer here still shows the official identity to the wrong
 * person - and the rules are the same list, so a drift between them is a hole. These are the four cases that matter.
 */
class CommunityAdminTest {
    private fun user(email: String?, verified: Boolean = true) =
        AuthUser(uid = "u1", name = null, email = email, photoUrl = null, emailVerified = verified)

    @Test fun theVerifiedAdminAddressIsAdmin() {
        assertTrue(CommunityAdmin.isAdmin(user("ahmedgamalhq@gmail.com")))
    }

    @Test fun theSameAddressUnverifiedIsNot() {
        assertFalse(CommunityAdmin.isAdmin(user("ahmedgamalhq@gmail.com", verified = false)))
    }

    @Test fun caseAndSpacesDoNotChangeTheAnswer() {
        assertTrue(CommunityAdmin.isAdmin(user("  AhmedGamalHQ@Gmail.com ")))
    }

    @Test fun anyoneElseIsNot() {
        assertFalse(CommunityAdmin.isAdmin(user("someone@example.com")))
        assertFalse(CommunityAdmin.isAdmin(user(null)))
        assertFalse(CommunityAdmin.isAdmin(null))
    }
}
