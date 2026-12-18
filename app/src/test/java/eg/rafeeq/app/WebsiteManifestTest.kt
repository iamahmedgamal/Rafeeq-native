package eg.rafeeq.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Guards the Play permission claim: billing-ktx sits in the shared Gradle
 * block, so its library manifest would declare com.android.vending.BILLING
 * on the website build too. The website flavour must remove it (it never
 * bills through Play); the main manifest must not declare it either, so
 * the Play build gets it from the library alone.
 */
class WebsiteManifestTest {
    private fun read(path: String): String {
        val candidates = listOf(File(path), File("app/$path"), File("../app/$path"))
        val file = candidates.firstOrNull { it.isFile }
        assertTrue("missing $path (tried ${candidates.map { it.path }})", file != null)
        return file!!.readText()
    }

    @Test fun websiteBuildRemovesBillingPermission() {
        val website = read("src/website/AndroidManifest.xml")
        assertTrue(
            website.contains(
                "<uses-permission android:name=\"com.android.vending.BILLING\" tools:node=\"remove\"/>"
            )
        )
    }

    @Test fun mainManifestDoesNotDeclareBillingPermission() {
        val main = read("src/main/AndroidManifest.xml")
        assertFalse(main.contains("com.android.vending.BILLING"))
    }
}
