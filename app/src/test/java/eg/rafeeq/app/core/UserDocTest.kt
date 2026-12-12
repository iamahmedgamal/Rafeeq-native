package eg.rafeeq.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The account record written when someone signs in from the phone. The dashboard reads this document to answer
 * "who is this", and signing in from the app used to write none of it: the row had an id and a family, nothing
 * else. The shape here is the web app's own (src/firebase.js), field for field.
 */
class UserDocTest {

    private val user = AuthUser(uid = "u1", name = "أحمد جمال", email = "Ahmed@Example.COM", photoUrl = null)

    private fun fields(firstSeen: Any? = null, lastSeen: Any? = "NOW") =
        UserDoc.fields(
            user = user,
            provider = UserDoc.PROVIDER_GOOGLE,
            device = "Samsung SM-A155F · Android 14",
            platform = "android",
            appVersion = "2.11.0",
            appBuild = "451",
            firstSeen = firstSeen,
            lastSeen = lastSeen,
        )

    @Test
    fun theIdentityFieldsAreTheOnesTheDashboardShows() {
        val f = fields()
        assertEquals("ahmed@example.com", f["email"], "the address is stored lowercased, as the web app stores it")
        assertEquals("أحمد جمال", f["name"], "Arabic name round-trips untouched")
        assertEquals("google.com", f["provider"], "the provider is the one the exchange used")
        assertEquals(true, f["native"], "the row says which client last touched it")
        assertEquals("Samsung SM-A155F · Android 14", f["device"], "the device string is the one the caller passed")
        assertEquals("android", f["platform"], "the platform names the client, as the web app does")
        assertEquals("2.11.0", f["appVersion"], "the version is recorded with the row")
        assertEquals("451", f["appBuild"], "the build number is recorded with the row")
    }

    @Test
    fun firstSeenIsOnlyWrittenWhenThereIsNone() {
        assertEquals(
            "a returning account keeps the date it was first seen",
            "2026-01-01",
            fields(firstSeen = "2026-01-01")["firstSeen"],
        )
        assertFalse(
            "a first sign-in leaves the field out instead of inventing a date",
            fields().containsKey("firstSeen"),
        )
    }

    @Test
    fun lastSeenIsTheServersClockNotThePhones() {
        assertEquals("NOW", fields()["lastSeen"], "lastSeen is whatever the caller passed, which is the server clock")
    }

    @Test
    fun aMissingNameOrEmailIsAnEmptyStringNotACrash() {
        val anon = AuthUser(uid = "u2", name = null, email = null, photoUrl = null)
        val f = UserDoc.fields(anon, UserDoc.PROVIDER_GOOGLE, "", "android", "1", "1", null, "NOW")
        assertEquals("", f["email"], "no email is an empty string, not a missing key")
        assertEquals("", f["name"], "no name is an empty string, not a missing key")
        assertTrue("the row still says how they signed in", f.containsKey("provider"))
    }

    @Test
    fun theCollectionIsTheOneTheWebAppWrites() {
        assertEquals("users", UserDoc.COLLECTION, "the same collection the web app writes")
    }
}
