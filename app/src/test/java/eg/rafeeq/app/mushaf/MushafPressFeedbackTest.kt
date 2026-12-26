package eg.rafeeq.app.mushaf

import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A long press that selects nothing says why.
 *
 * The frame that proved the press reaches the app also proved what followed it: with the coordinate DB on disk and
 * this page's ayah meta missing, the press produced no selection, no actions row and no word - the same silence the
 * vault had (main, 25 Dec). These three cases are the whole rule:
 *
 * - no coordinate DB: say the data cannot be downloaded (the message the screen already had);
 * - DB present, this page's meta FETCHED AND FAILED: say the page's verse data did not arrive;
 * - DB present, meta present: the finger landed on blank paper, and that stays a deliberate silent miss.
 */
class MushafPressFeedbackTest {

    @Test
    fun `no coordinate database says so`() {
        val msg = MushafPressFeedback.forMiss(highlightsAvailable = false, metaFailed = false)
        assertNotNull("a missing DB is not silence", msg)
    }

    @Test
    fun `a page whose meta failed says so, and says something else than the DB case`() {
        val metaFailed = MushafPressFeedback.forMiss(highlightsAvailable = true, metaFailed = true)
        assertNotNull("a failed meta fetch is not silence", metaFailed)
        val noDb = MushafPressFeedback.forMiss(highlightsAvailable = false, metaFailed = false)
        assertTrue("the two failures read differently to the person", metaFailed != noDb)
    }

    @Test
    fun `a press on blank paper stays a silent miss`() {
        // The DB is here and the meta is here: there is no ayah under the finger to answer for, and a line on every
        // stray press would be noise, not information.
        assertNull(MushafPressFeedback.forMiss(highlightsAvailable = true, metaFailed = false))
    }
}
