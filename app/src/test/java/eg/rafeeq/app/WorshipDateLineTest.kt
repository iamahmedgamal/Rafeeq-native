package eg.rafeeq.app

import eg.rafeeq.app.worship.WorshipDateFormat
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The prayer tab's date line, and the one case that reached the screen wrong.
 *
 * The build-451 capture of «صلاتك» showed «4 رجب 1448 · Dec 2026 13»: AlAdhan also sends the day as «13 Dec 2026»,
 * `dmy()` did not recognise it, the English month passed straight through, and bidi drew it with the year in the
 * middle. Every case below keeps the day first and the month numeric.
 */
class WorshipDateLineTest {

    @Test fun isoDayBecomesDayMonthYear() {
        assertEquals("an ISO day renders day/month/year", "13/12/2026", WorshipDateFormat.dmy("2026-12-13"))
    }

    @Test fun englishReadableBecomesDayMonthYear() {
        assertEquals("the API's «13 Dec 2026» must not survive as a Latin month", "13/12/2026", WorshipDateFormat.dmy("13 Dec 2026"))
        assertEquals("a long month name reads the same", "3/12/2026", WorshipDateFormat.dmy("3 December 2026"))
    }

    @Test fun aNumericDayIsLeftAlone() {
        assertEquals("a day already written d/m/yyyy is unchanged", "13/12/2026", WorshipDateFormat.dmy("13/12/2026"))
    }

    @Test fun theLineIsHijriThenTheNumericDay() {
        assertEquals(
            "the line the prayer tab draws",
            "4 رجب 1448 · 13/12/2026",
            WorshipDateFormat.dateLine("04-07-1448", "2026-12-13", "13 Dec 2026")
        )
    }

    @Test fun aSnapshotCachedWithoutItsDateKeyStillReadsRight() {
        assertEquals(
            "a snapshot saved before the line used dateKey falls back to the readable day, not to an English month",
            "4 رجب 1448 · 13/12/2026",
            WorshipDateFormat.dateLine("04-07-1448", "", "13 Dec 2026")
        )
    }

    @Test fun nothingToShowIsAnEmptyLineNotASeparator() {
        assertEquals("", "", WorshipDateFormat.dateLine("", "", ""))
        assertEquals("only the day", "13/12/2026", WorshipDateFormat.dateLine("", "2026-12-13", ""))
        assertEquals("only the Hijri day", "4 رجب 1448", WorshipDateFormat.dateLine("04-07-1448", "", ""))
    }
}
