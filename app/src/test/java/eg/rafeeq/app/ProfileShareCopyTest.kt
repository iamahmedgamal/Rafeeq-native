package eg.rafeeq.app

import eg.rafeeq.app.profile.ProfileLogic
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The invitation text is the one place the app tells a stranger what they get. While points cannot be earned or
 * moved, it must not promise them.
 */
class ProfileShareCopyTest {

    @Test fun withoutRewardsTheInvitationPromisesNoPoints() {
        val text = ProfileLogic.shareBase(null, "RFQ123", rewards = false)
        assertTrue(text.contains("RFQ123"))
        assertFalse("no points promise", text.contains("نقط"))
        assertFalse("nothing is given immediately", text.contains("فوراً"))
    }

    @Test fun withRewardsTheLegacyTextIsUsed() {
        val text = ProfileLogic.shareBase(null, "RFQ123", rewards = true)
        assertTrue(text.contains("RFQ123"))
        assertTrue(text.contains("نقط"))
    }

    @Test fun remoteCopyStillWinsWhenTheServerSendsIt() {
        val remote = "نزّل رفيق واستخدم {CODE}"
        assertTrue(ProfileLogic.shareBase(remote, "RFQ123", rewards = false).contains("RFQ123"))
    }
}
