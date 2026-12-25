package eg.rafeeq.app.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The account record written when someone signs in from the phone. The dashboard reads this document to answer
 * "who is this", and signing in from the app used to write none of it: the row had an id and a family, nothing
 * else. The shape here is the web app's own (src/firebase.js), field for field.
 *
 * JUnit 4 in this project takes the message first: assertEquals(message, expected, actual).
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
        assertEquals("the address is stored lowercased, as the web app stores it", "ahmed@example.com", f["email"])
        assertEquals("Arabic name round-trips untouched", "أحمد جمال", f["name"])
        assertEquals("the provider is the one the exchange used", "google.com", f["provider"])
        assertEquals("the row says which client last touched it", true, f["native"])
        assertEquals("the device string is the one the caller passed", "Samsung SM-A155F · Android 14", f["device"])
        assertEquals("the platform names the client, as the web app does", "android", f["platform"])
        assertEquals("the version is recorded with the row", "2.11.0", f["appVersion"])
        assertEquals("the build number is recorded with the row", "451", f["appBuild"])
    }

    @Test
    fun firstSeenIsOnlyWrittenWhenCreatingANewRecord() {
        val iso = "2026-12-25T10:00:00Z"
        assertEquals(iso, UserDoc.firstSeenForWrite(false, iso))
        assertEquals(null, UserDoc.firstSeenForWrite(true, iso))
        assertEquals(
            "a returning account keeps the date it was first seen",
            "2026-01-01",
            fields(firstSeen = "2026-01-01")["firstSeen"],
        )
        assertFalse(
            "an existing row with unknown date leaves the field out instead of inventing history",
            fields().containsKey("firstSeen"),
        )
    }

    @Test
    fun lastSeenIsTheServersClockNotThePhones() {
        assertEquals("lastSeen is whatever the caller passed, which is the server clock", "NOW", fields()["lastSeen"])
    }

    @Test
    fun aMissingNameOrEmailIsAnEmptyStringNotACrash() {
        val anon = AuthUser(uid = "u2", name = null, email = null, photoUrl = null)
        val f = UserDoc.fields(anon, UserDoc.PROVIDER_GOOGLE, "", "android", "1", "1", null, "NOW")
        assertEquals("no email is an empty string, not a missing key", "", f["email"])
        assertEquals("no name is an empty string, not a missing key", "", f["name"])
        assertTrue("the row still says how they signed in", f.containsKey("provider"))
    }

    @Test
    fun theCollectionIsTheOneTheWebAppWrites() {
        assertEquals("the same collection the web app writes", "users", UserDoc.COLLECTION)
    }
}
