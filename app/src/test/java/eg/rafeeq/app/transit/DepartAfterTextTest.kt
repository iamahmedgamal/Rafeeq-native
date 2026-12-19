package eg.rafeeq.app.transit

import eg.rafeeq.app.i18n.Strings
import eg.rafeeq.app.i18n.TransitServicesChrome
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * One wording for the departure-filter line, shared by the bus board and the train board. The boards differ
 * in how they render the time (the train board wraps it in `ltr`, the bus board does not), and that stays the
 * caller's choice — what these tests pin is that the sentence and the "no time set" case cannot drift again.
 */
class DepartAfterTextTest {

    @After fun resetLanguage() { Strings.lang = "ar" }

    @Test fun noTimeSaysAnyTimeAndNeverFormatsOne() {
        var formatted = false
        val line = DepartAfterText.label(null) { formatted = true; "14:30" }
        assertEquals(TransitServicesChrome.tr("القيام: أي وقت"), line)
        assertEquals(false, formatted)
    }

    @Test fun aSetTimeGoesThroughTheCallersFormatter() {
        assertEquals(
            TransitServicesChrome.tr("القيام بعد {time}", mapOf("time" to "14:30")),
            DepartAfterText.label(870) { "14:30" },
        )
    }

    @Test fun theEnglishDictionarySpeaksTheSameLine() {
        Strings.lang = "en"
        assertEquals("Departure: any time", DepartAfterText.label(null) { "14:30" })
        assertEquals("Departing after 14:30", DepartAfterText.label(870) { "14:30" })
    }
}
