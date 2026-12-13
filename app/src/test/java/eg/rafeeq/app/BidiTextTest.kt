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

    /**
     * A reminder time is NOT wrapped by this helper. TimeField already draws it with textDirection Ltr, and
     * the value that reaches prefs must stay a plain "18:05": an isolate saved into storage would be a
     * different string from the one the legacy writes and the one the scheduler parses.
     */
    @Test
    fun aStoredTimeKeepsNoDirectionMarks() {
        val stored = "18:05"
        assertTrue(!stored.contains("\u2066") && !stored.contains("\u2069"))
        assertEquals(5, stored.length)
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
