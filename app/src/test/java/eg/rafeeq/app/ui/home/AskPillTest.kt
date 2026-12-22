package eg.rafeeq.app.ui.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The pill's contract with the shell (22 Dec). The pill is drawn by the shell and its tap comes back through
 * [AskPill.request], so two things have to hold: the tap is a nonce rather than a flag (two taps in a row both
 * open the sheet), and home's own answer decides whether the shell draws anything at all.
 */
class AskPillTest {

    @Test fun everyTapIsItsOwnValue() {
        val before = AskPill.tap
        AskPill.request()
        val first = AskPill.tap
        AskPill.request()
        val second = AskPill.tap
        assertNotEquals("a tap must not leave the value where it was", before, first)
        assertNotEquals("two taps must not collapse into one", first, second)
        assertTrue("a tap must never read as 'no tap'", first != 0L && second != 0L)
    }

    @Test fun homeDecidesWhatTheShellDraws() {
        AskPill.shown = false
        assertEquals(false, AskPill.shown)
        AskPill.shown = true
        assertEquals(true, AskPill.shown)
        AskPill.shown = false
    }
}
