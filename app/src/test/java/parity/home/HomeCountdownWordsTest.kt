package parity.home

import eg.rafeeq.app.ui.home.HomeCountdown
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The prayer card's countdown in words (Muse, 2026-12-19: «عدّاد بالكلمات بلا ثوانٍ»).
 *
 * Minutes round up so the card never says a prayer is zero minutes away while it is still ahead, and the
 * Arabic counts its minutes properly instead of «1 دقيقة».
 */
class HomeCountdownWordsTest {

    private val minute = 60_000L
    private val hour = 60 * minute
    private fun at(ms: Long) = HomeCountdown.words(0L, ms)

    @Test
    fun underAMinuteIsSaidInWords() {
        assertEquals("أقل من دقيقة", at(0L))
        assertEquals("أقل من دقيقة", at(1_000L))
        assertEquals("أقل من دقيقة", at(59_000L))
        assertEquals("أقل من دقيقة", HomeCountdown.words(10_000L, 5_000L))
    }

    @Test
    fun theLastSecondsBeforeTheMinuteStillReadAsOneMinute() {
        assertEquals("دقيقة", at(60_000L))
        assertEquals("دقيقة", at(60_500L))
        assertEquals("دقيقة", at(89_000L))
        assertEquals("دقيقتين", at(91_000L))
        assertEquals("دقيقتين", at(2 * minute))
        assertEquals("3 دقايق", at(3 * minute))
        assertEquals("10 دقايق", at(10 * minute))
        assertEquals("11 دقيقة", at(11 * minute))
    }

    @Test
    fun hoursCountInArabicToo() {
        assertEquals("ساعة", at(hour))
        assertEquals("ساعتين", at(2 * hour))
        assertEquals("3 ساعات", at(3 * hour))
        // مسافة حوالين الواو (أحمد، 21 Dec): «10 ساعات و44 دقيقة» كانت الواو بتلزق في الأرقام وتتقري «44g».
        assertEquals("ساعة و 5 دقايق", at(hour + 5 * minute))
        assertEquals("ساعتين و 11 دقيقة", at(2 * hour + 11 * minute))
    }

    @Test
    fun noSecondsAreEverPrinted() {
        for (ms in listOf(65_000L, 3_723_000L, 7_199_000L)) {
            val text = at(ms)
            assert(!text.contains(":")) { "a colon means a clock, not words: $text" }
            assert(!text.contains("ثانية")) { "seconds must not appear: $text" }
        }
    }
}
