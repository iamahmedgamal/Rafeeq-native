package parity.profile

import eg.rafeeq.app.profile.ProfileLogic
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The account header's user, built from the sign-in plus the community profile (users/{uid}).
 *
 * This is the link that was missing: the sheet saved avatarId/frameId/backgroundId and the header kept
 * av_1/default/"" because ProfileUser was built from the auth alone. These cases pin the merge down.
 */
class ProfileUserMergeTest {

    @Test
    fun theChosenAppearanceReachesTheHeader() {
        val profile = mapOf(
            "displayName" to "أحمد",
            "username" to "ahmed",
            "avatarId" to "studio_nile",
            "frameId" to "studio_gold",
            "backgroundId" to "studio_night",
            "nameColor" to "#D97706",
            "points" to 120,
            "referralsCount" to 3,
        )
        val u = ProfileLogic.userFromProfile("a@b.c", "uid-1", "Ahmed G", profile)
        assertEquals("studio_nile", u.avatarId)
        assertEquals("studio_gold", u.frameId)
        assertEquals("studio_night", u.backgroundId)
        assertEquals("#D97706", u.nameColor)
        assertEquals("أحمد", u.communityName)
        assertEquals("ahmed", u.username)
        assertEquals(120, u.points)
        assertEquals(3, u.referralsCount)
    }

    @Test
    fun aCustomAvatarUrlSurvivesTheMerge() {
        val jpeg = "data:image/jpeg;base64,/9j/4AAQSkZJRgABAQAAAQABAAD/2wBDAAg="
        val u = ProfileLogic.userFromProfile("a@b.c", "uid-1", "Ahmed", mapOf("avatarId" to jpeg))
        assertEquals(jpeg, u.avatarId)
    }

    @Test
    fun aMissingProfileLeavesTheAccountAsItWas() {
        val u = ProfileLogic.userFromProfile("a@b.c", "uid-1", "Ahmed G", null)
        assertEquals("av_1", u.avatarId)
        assertEquals("default", u.frameId)
        assertEquals("", u.backgroundId)
        assertEquals("Ahmed G", u.displayName)
        assertEquals("", u.communityName)
        assertEquals(0, u.points)
        assertEquals("a@b.c", u.email)
        assertEquals("", u.referralCode)
    }

    @Test
    fun theDocumentsPlaceholderNameIsNotAName() {
        val u = ProfileLogic.userFromProfile("a@b.c", "uid-1", "Ahmed G", mapOf("displayName" to "مستخدم رفيق"))
        assertEquals("Ahmed G", u.displayName)
        assertEquals("", u.communityName)
        assertEquals("Ahmed G", ProfileLogic.headerName(u))
    }

    @Test
    fun pointsArriveAsAnyNumberType() {
        val u = ProfileLogic.userFromProfile("a@b.c", "u", "A", mapOf("points" to 12.0, "referralsCount" to 2L))
        assertEquals(12, u.points)
        assertEquals(2, u.referralsCount)
    }
    @Test fun onlyRegisteredReferralCodesAreShared() {
        val raw = mapOf("referralCode" to "RFQ12ABCD", "referredBy" to "inviter")
        val u = ProfileLogic.userFromProfile("a@b.c", "uid-1", "A", raw)
        assertEquals("RFQ12ABCD", u.referralCode)
        assertEquals("inviter", u.referredBy)
        assertEquals("", ProfileLogic.registeredReferralCode("RFQ/invalid"))
        assertEquals("RFQ12ABCD", ProfileLogic.claimReferralCode(" rfq12abcd "))
        assertEquals("", ProfileLogic.claimReferralCode("x"))
    }
}
