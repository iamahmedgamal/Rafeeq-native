package eg.rafeeq.app.profile

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotNull
import org.junit.Test
import eg.rafeeq.app.core.FakeHttp

/**
 * What counts as an update. Every field is load-bearing: a manifest that names another package, a build that
 * is not newer, or an APK URL that does not belong to the version it claims is a reason to install nothing,
 * not something to be lenient about.
 */
class UpdateCheckTest {

    private fun manifest(
        version: String = "2.11.0",
        build: Int = 451,
        packageName: String = "eg.rafeeq.app",
        sha: String = "a".repeat(64),
        apkUrl: String? = null,
    ) = JSONObject()
        .put("version", version)
        .put("build", build)
        .put("packageName", packageName)
        .put("apkSha256", sha)
        .put("apkUrl", apkUrl ?: UpdateCheck.apkUrlFor(version))
        .put("size", 17_853_300L)

    @Test fun aNewerBuildWithEveryFieldIntactIsAnUpdate() {
        val m = UpdateCheck.parse(manifest(), currentBuild = 450)
        assertNotNull("a newer build must be offered", m)
        assertEquals("version is carried through", "2.11.0", m!!.version)
        assertEquals("build is carried through", 451, m.build)
    }

    @Test fun theSameBuildIsNotAnUpdate() {
        assertNull("the installed build is not an update", UpdateCheck.parse(manifest(build = 451), 451))
    }

    @Test fun anOlderBuildIsNotAnUpdate() {
        assertNull("a build behind the installed one must never be offered", UpdateCheck.parse(manifest(build = 400), 451))
    }

    @Test fun anotherPackageIsNotAnUpdate() {
        assertNull("a manifest for a different app is not ours", UpdateCheck.parse(manifest(packageName = "com.other.app"), 450))
    }

    @Test fun aVersionThatIsNotSemverIsNotAnUpdate() {
        assertNull("a non-semver version cannot be pinned to a release tag", UpdateCheck.parse(manifest(version = "2.11"), 450))
    }

    @Test fun aFingerprintThatIsNotSixtyFourHexIsNotAnUpdate() {
        assertNull("a short fingerprint is not a fingerprint", UpdateCheck.parse(manifest(sha = "abc123"), 450))
        assertNotNull("an upper-case fingerprint is the same fingerprint", UpdateCheck.parse(manifest(sha = "A".repeat(64)), 450))
    }

    @Test fun anApkUrlThatIsNotTheVersionedReleaseIsNotAnUpdate() {
        val wrong = manifest().put("apkUrl", "https://example.com/rafeeq.apk")
        assertNull("an APK from anywhere but the release is not installed", UpdateCheck.parse(wrong, 450))
    }

    @Test fun aBuildThatIsNotANumberIsNotAnUpdate() {
        val notNumber = manifest().put("build", "451")
        assertNull("a string build cannot be compared", UpdateCheck.parse(notNumber, 450))
    }

    @Test fun sha256MatchesTheKnownVector() {
        assertEquals(
            "sha256 of 'abc' is the published vector",
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            UpdateInstall.sha256("abc".toByteArray()),
        )
    }

    @Test fun aMismatchedFingerprintStopsBeforeAnyFileIsWritten() = runBlocking {
        val http = object : eg.rafeeq.app.core.Http {
            override suspend fun getJson(path: String, headers: Map<String, String>): JSONObject? = null
            override suspend fun postJson(path: String, body: JSONObject, headers: Map<String, String>): JSONObject? = null
            override suspend fun getBytes(url: String): ByteArray = "not the published apk".toByteArray()
        }
        val target = java.io.File.createTempFile("rafeeq-update-test", ".apk")
        val m = UpdateManifest("2.11.0", 451, UpdateCheck.apkUrlFor("2.11.0"), "b".repeat(64), 1)
        val r = UpdateInstall.download(http, m, target)
        assertNull("nothing may be written when the fingerprint does not match", r.getOrNull())
        assertEquals("the rejected download is deleted, not left behind", false, target.exists())
        Unit
    }

    @Test fun aMatchingFingerprintWritesTheFile() = runBlocking {
        val bytes = "the real apk bytes".toByteArray()
        val http = object : eg.rafeeq.app.core.Http {
            override suspend fun getJson(path: String, headers: Map<String, String>): JSONObject? = null
            override suspend fun postJson(path: String, body: JSONObject, headers: Map<String, String>): JSONObject? = null
            override suspend fun getBytes(url: String): ByteArray = bytes
        }
        val target = java.io.File.createTempFile("rafeeq-update-test", ".apk")
        val m = UpdateManifest("2.11.0", 451, UpdateCheck.apkUrlFor("2.11.0"), UpdateInstall.sha256(bytes), bytes.size.toLong())
        val r = UpdateInstall.download(http, m, target)
        assertNotNull("a verified download is handed on", r.getOrNull())
        assertEquals("the file on disk is the verified bytes", bytes.size, target.length().toInt())
        target.delete()
        Unit
    }

    @Test fun verifyHashesTheFileOnDiskAndDeletesAMismatch() {
        val bytes = ByteArray(200_000) { (it % 251).toByte() }
        val target = java.io.File.createTempFile("rafeeq-update-verify", ".apk")
        target.writeBytes(bytes)
        assertTrue("the streamed fingerprint matches the bytes", UpdateInstall.verify(target, UpdateInstall.sha256(bytes)))
        assertTrue("a matching file is kept for the installer", target.exists())
        assertEquals("a mismatched fingerprint verifies nothing", false, UpdateInstall.verify(target, "c".repeat(64)))
        assertEquals("the rejected file is deleted, not left behind", false, target.exists())
    }

    @Test fun thePublishedFloorBlocksOnlyBuildsBelowIt() {
        val policy = UpdateCheck.parsePolicy(org.json.JSONObject().put("updateMode", "optional").put("minSupportedBuild", 400))
        assertTrue("a build below the floor must be blocked", UpdateCheck.mustUpdate(policy, 399))
        assertEquals("a build at the floor is supported", false, UpdateCheck.mustUpdate(policy, 400))
        assertEquals("a build above the floor is supported", false, UpdateCheck.mustUpdate(policy, 451))
    }

    @Test fun aPolicyThatCannotBeReadFallsBackToTheBanner() {
        val missing = UpdateCheck.parsePolicy(org.json.JSONObject())
        assertEquals("no published mode means the banner, not a wall", "optional", missing.mode)
        assertEquals("no published floor blocks nothing", 0, missing.minSupportedBuild)
        val junk = UpdateCheck.parsePolicy(org.json.JSONObject().put("updateMode", "block-everything").put("minSupportedBuild", 999))
        assertEquals("an unknown mode is not obeyed", "optional", junk.mode)
        assertEquals("an unknown mode cannot block a build", false, UpdateCheck.mustUpdate(junk, 451))
    }

    @Test fun silentAndMandatoryAreCarriedThrough() {
        val silent = UpdateCheck.parsePolicy(org.json.JSONObject().put("updateMode", "silent"))
        assertTrue("silent must stay silent", silent.silent)
        val mandatory = UpdateCheck.parsePolicy(org.json.JSONObject().put("updateMode", "mandatory"))
        assertTrue("mandatory must stay mandatory", mandatory.mandatory)
    }

    @Test fun mandatoryBlocksOnlyWhenANewerManifestExists() {
        val mandatory = UpdateCheck.parsePolicy(org.json.JSONObject().put("updateMode", "mandatory"))
        assertTrue("mandatory with an installable release is a wall", UpdateCheck.blocksApp(mandatory, 451, hasNewerManifest = true))
        assertEquals("mandatory ahead of its release walls nothing", false, UpdateCheck.blocksApp(mandatory, 451, hasNewerManifest = false))
        val floored = UpdateCheck.parsePolicy(org.json.JSONObject().put("updateMode", "optional").put("minSupportedBuild", 452))
        assertTrue("the published floor blocks even with no manifest to install", UpdateCheck.blocksApp(floored, 451, hasNewerManifest = false))
        val optional = UpdateCheck.parsePolicy(org.json.JSONObject().put("updateMode", "optional"))
        assertEquals("optional never blocks", false, UpdateCheck.blocksApp(optional, 451, hasNewerManifest = true))
    }

    @Test fun aManifestThatDoesNotAnswerOffersNothing() = runBlocking {
        assertNull("no manifest, no update", UpdateCheck.newer(FakeHttp(emptyMap()), 450))
    }
    @Test fun dashboardNotesBelongOnlyToTheMatchingVerifiedRelease() {
        val candidate = manifest().put("showWhatsNew", true)
            .put("notesAr", "تحسينات").put("notesEn", "Improvements")
        val policy = UpdateCheck.parsePolicy(JSONObject().put("updateMode", "optional").put("release", candidate))
        val matching = UpdateCheck.parse(manifest(), 450)!!
        assertEquals("Improvements", policy.notes!!.forManifest(matching, true))
        assertEquals("تحسينات", policy.notes!!.forManifest(matching, false))
        assertEquals("", policy.notes!!.forManifest(matching.copy(build = 452), true))
        assertEquals("", policy.notes!!.forManifest(matching.copy(apkSha256 = "b".repeat(64)), true))
        assertEquals("", policy.notes!!.copy(show = false).forManifest(matching, true))
    }
}
