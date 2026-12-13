package eg.rafeeq.app

import eg.rafeeq.app.core.AndroidUrlOpener
import eg.rafeeq.app.core.NoUrlOpener
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Links open in the browser and nowhere else. The scheme check is the part worth pinning: a screen that passes
 * something other than http or https must not reach the system as an intent.
 */
class UrlOpenerTest {

    @Test
    fun theShippedDefaultOpensNothing() {
        assertFalse(NoUrlOpener.available())
        assertFalse(NoUrlOpener.open("https://rafeeq.app/"))
    }

    @Test
    fun httpAndHttpsAreAccepted() {
        assertTrue(AndroidUrlOpener.isWebUrl("https://rafeeq.app/privacy-play.html"))
        assertTrue(AndroidUrlOpener.isWebUrl("http://example.com"))
        assertTrue(AndroidUrlOpener.isWebUrl("  https://rafeeq.app/  "))
    }

    @Test
    fun otherSchemesAreRefused() {
        assertFalse(AndroidUrlOpener.isWebUrl("javascript:alert(1)"))
        assertFalse(AndroidUrlOpener.isWebUrl("intent://scan/#Intent;scheme=zxing;end"))
        assertFalse(AndroidUrlOpener.isWebUrl("file:///data/local/tmp/x.html"))
        assertFalse(AndroidUrlOpener.isWebUrl("market://details?id=eg.rafeeq.app"))
        assertFalse(AndroidUrlOpener.isWebUrl("rafeeq.app"))
        assertFalse(AndroidUrlOpener.isWebUrl("https://"))
    }
}
