package eg.rafeeq.app

import eg.rafeeq.app.ui.ltr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * One assertion per bidi site that needed isolating, in the dose-counter style: the numbers that can flip are
 * wrapped, and the ones that cannot are left alone.
 */
class BidiTextTest {

    private fun isolated(text: String) = text.startsWith("\u2066") && text.endsWith("\u2069")

    @Test
    fun aReminderTimeIsIsolatedSoRtlCannotSwapIt() {
        val shown = ltr("18:05")
        assertTrue("18:05 renders as 05:18 in RTL without an isolate", isolated(shown))
        assertEquals("\u206618:05\u2069", shown)
    }

    @Test
    fun aRangeKeepsItsLowEndFirst() {
        val shown = ltr("60 - 75")
        assertTrue(isolated(shown))
        assertTrue(shown.indexOf("60") < shown.indexOf("75"))
    }

    @Test
    fun aRatioKeepsItsNumeratorFirst() {
        val shown = ltr("0/500")
        assertTrue(isolated(shown))
        assertTrue(shown.indexOf("0") < shown.indexOf("500"))
    }

    @Test
    fun aDatePlaceholderIsIsolated() {
        assertTrue(isolated(ltr("05/03/2026")))
    }

    @Test
    fun aPercentKeepsTheNumberBeforeTheSign() {
        val shown = ltr("42%")
        assertTrue(isolated(shown))
        assertTrue(shown.indexOf("42") < shown.indexOf("%"))
    }
}
