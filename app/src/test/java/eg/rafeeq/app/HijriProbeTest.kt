package eg.rafeeq.app

import eg.rafeeq.app.ui.home.DateText
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

/**
 * Umm al-Qura conversion, checked against a published table (aladhan.com Gregorian-Hijri calendar for
 * June and December 2026) rather than against the converter's own output. The dates are the boundaries:
 * a 1 Muharram, a 1 Rajab, and the 29th of a month that ends short, so an off-by-one in the month index
 * or a wrong month-length table fails here instead of in the middle of a month where it hides.
 */
class HijriProbeTest {
    private fun d(y: Int, m: Int, day: Int) = Calendar.getInstance(TimeZone.getTimeZone("Africa/Cairo")).apply {
        clear(); set(y, m - 1, day, 12, 0, 0)
    }.time

    @Test fun matchesUmmAlQuraAtBoundaries() {
        assertEquals("25 جمادى الآخرة 1448", DateText.hijriWords(d(2026, 12, 5)))
        // the short month: Jumada al-Akhirah 1448 runs 29 days, so the 9th is its last day
        assertEquals("29 جمادى الآخرة 1448", DateText.hijriWords(d(2026, 12, 9)))
        assertEquals("1 رجب 1448", DateText.hijriWords(d(2026, 12, 10)))
        // a year boundary: 29 Dhul Hijjah 1447, then 1 Muharram 1448
        assertEquals("29 ذو الحجة 1447", DateText.hijriWords(d(2026, 6, 15)))
        assertEquals("1 محرم 1448", DateText.hijriWords(d(2026, 6, 16)))
    }

    /** The prayer card formats the API's «25-06-1448»; anything else passes through untouched, as legacy does. */
    @Test fun apiStringToWords() {
        assertEquals("25 جمادى الآخرة 1448", DateText.hijriApiToWords("25-06-1448"))
        assertEquals("1 محرم 1448", DateText.hijriApiToWords("1-01-1448"))
        assertEquals("", DateText.hijriApiToWords(""))
        assertEquals("already words", DateText.hijriApiToWords("already words"))
    }
}
