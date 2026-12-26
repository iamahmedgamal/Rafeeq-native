package eg.rafeeq.app.community

import org.junit.Assert.*
import org.junit.Test

class IdentityBadgeTest {
    @Test fun sourceFieldsAndOfficialPrecedence() {
        assertEquals(IdentityBadge.OFFICIAL, IdentityBadge.author(mapOf("official" to true,"authorVerified" to true)))
        assertEquals(IdentityBadge.OFFICIAL, IdentityBadge.author(mapOf("isOfficialRafeeq" to true)))
        assertEquals(IdentityBadge.VERIFIED, IdentityBadge.author(mapOf("authorVerified" to true)))
        assertEquals(IdentityBadge.VERIFIED, IdentityBadge.profile(mapOf("isVerified" to true)))
        assertEquals(IdentityBadge.OFFICIAL, IdentityBadge.profile(mapOf("isOfficial" to true,"isVerified" to true)))
    }
    @Test fun noInferenceFromCustomTagsAuthEmailOrOtherSurface() {
        assertNull(IdentityBadge.author(mapOf("authorCustomTag" to mapOf("label" to "moderator"), "authorIsPro" to true,"emailVerified" to true)))
        assertNull(IdentityBadge.author(mapOf("authorVerified" to "true", "isVerified" to true)))
        assertNull(IdentityBadge.profile(mapOf("authorVerified" to true,"emailVerified" to true,"role" to "moderator")))
        assertNull(IdentityBadge.profile(mapOf("isVerified" to false)))
    }
}
