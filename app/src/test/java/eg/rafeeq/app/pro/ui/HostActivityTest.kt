package eg.rafeeq.app.pro.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * The Play build's «اشترك» button threw `IllegalStateException("تعذر فتح الدفع دلوقتي")` because the Activity was
 * looked for in `LocalContext`, which MainActivity replaces with a configuration context (21 Dec). The rule is now:
 * the host from `LocalHostActivity` first, the context walk only as a fallback.
 */
class HostActivityTest {

    @Test fun theHostWinsOverTheContext() {
        var fallbackAsked = false
        val answer = firstNonNull("host-activity") { fallbackAsked = true; "context-activity" }
        assertEquals("host-activity", answer)
        assertFalse("the fallback must not be consulted when a host exists", fallbackAsked)
    }

    @Test fun withoutAHostTheFallbackIsAsked() {
        assertEquals("context-activity", firstNonNull<String>(null) { "context-activity" })
    }

    @Test fun noHostAndNoFallbackIsNullNotAnException() {
        assertNull(firstNonNull<String>(null) { null })
    }

    @Test fun bothBillingScreensTakeTheActivityFromTheHost() {
        for (path in listOf(
            "src/main/java/eg/rafeeq/app/pro/ui/ProWall.kt",
            "src/main/java/eg/rafeeq/app/pro/ui/ProPaywall.kt",
        )) {
            val file = listOf(File(path), File("app/$path")).firstOrNull { it.isFile }
                ?: error("missing $path from ${File("").absolutePath}")
            val source = file.readText()
            assertTrue("$path must read LocalHostActivity", source.contains("LocalHostActivity.current"))
            assertTrue("$path must resolve through resolveHostActivity", source.contains("resolveHostActivity("))
            // The trap itself: a bare context walk in the billing path.
            assertFalse("$path must not walk the context for the Activity", source.contains("context.findActivity()"))
        }
    }
}
