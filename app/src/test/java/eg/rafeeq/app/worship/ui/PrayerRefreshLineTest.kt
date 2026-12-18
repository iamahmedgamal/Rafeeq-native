package eg.rafeeq.app.worship.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** One sentence per state: the new line can never appear beside the one that already exists. */
class PrayerRefreshLineTest {

    @Test
    fun `a first fetch that failed with nothing on screen gets the line`() {
        assertTrue(PrayerRefreshLine.showsNoTimesLine(failed = true, hasTimes = false))
    }

    @Test
    fun `a failed refresh with times showing keeps the row it already had and never gets this one`() {
        assertFalse(PrayerRefreshLine.showsNoTimesLine(failed = true, hasTimes = true))
    }

    @Test
    fun `no failure and no refresh means no line at all`() {
        assertFalse(PrayerRefreshLine.showsNoTimesLine(failed = false, hasTimes = false))
        assertFalse(PrayerRefreshLine.showsNoTimesLine(failed = false, hasTimes = true))
    }

    @Test
    fun `the sentence is the approved one, word for word`() {
        assertEquals("\u0645\u0634 \u0642\u0627\u062f\u0631\u064a\u0646 \u0646\u062c\u064a\u0628 \u0627\u0644\u0645\u0648\u0627\u0642\u064a\u062a \u062f\u0644\u0648\u0642\u062a\u064a.", PrayerRefreshLine.NO_TIMES)
        assertEquals("\u062c\u0631\u0651\u0628 \u062a\u0627\u0646\u064a", PrayerRefreshLine.RETRY)
    }
}
