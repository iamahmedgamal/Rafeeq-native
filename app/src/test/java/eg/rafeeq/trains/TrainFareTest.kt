package eg.rafeeq.trains

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * One price shape on the trains screen (review, 21 Dec): the fraction is kept, the currency is never isolated with
 * the number, and the digits are Western whatever the phone's locale is.
 */
class TrainFareTest {

    private val lri = "\u2066"
    private val pdi = "\u2069"

    @Test fun aWholeFareShowsNoDecimals() {
        assertEquals(lri + "330" + pdi, TrainFare.digits(330.0))
    }

    @Test fun aFractionIsKeptInsteadOfCut() {
        // toInt() printed 12 for a 12.50 fare: a wrong number, not a formatting choice.
        assertEquals(lri + "12.50" + pdi, TrainFare.digits(12.5))
        assertEquals(lri + "12.05" + pdi, TrainFare.digits(12.05))
        assertEquals(lri + "0.75" + pdi, TrainFare.digits(0.75))
    }

    @Test fun theDigitsAreIsolatedAndTheCurrencyIsNot() {
        val text = TrainFare.text(330.0)
        assertTrue(text.startsWith(lri + "330" + pdi))
        assertTrue("the currency must follow the isolate, not be inside it", text.contains(pdi + " "))
        assertEquals(1, Regex(Regex.escape(lri)).findAll(text).count())
    }

    @Test fun anArabicPhoneLocaleStillPrintsWesternDigits() {
        val before = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale("ar", "EG"))
            assertEquals(lri + "330" + pdi, TrainFare.digits(330.0))
            assertEquals(lri + "12.50" + pdi, TrainFare.digits(12.5))
        } finally {
            java.util.Locale.setDefault(before)
        }
    }
}
