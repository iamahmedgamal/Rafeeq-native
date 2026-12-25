package eg.rafeeq.app.i18n

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Closes the review's claim that the English build prints «3 رحلات في المسار ده» (main, 24 Dec 15:27: a test, not an
 * argument). ArabicCount answers the counted noun itself when the app is in English, so the dictionary never has to
 * carry the Arabic plural forms, and the sentence around it is a translated key.
 */
class ArabicCountEnglishTest {

    private val before = Strings.lang

    @After fun restore() {
        Strings.lang = before
    }

    @Test fun englishAsksForTheEnglishNoun() {
        Strings.lang = "en"
        assertEquals("trip", ArabicCount.trips(1))
        assertEquals("trips", ArabicCount.trips(3))
        assertEquals("seat", ArabicCount.seats(1))
        assertEquals("seats", ArabicCount.seats(5))
        assertEquals("station", ArabicCount.stations(1))
        assertEquals("stations", ArabicCount.stations(39))
    }

    @Test fun arabicKeepsItsFourForms() {
        Strings.lang = "ar"
        assertEquals("رحلة", ArabicCount.trips(1))
        assertEquals("رحلتين", ArabicCount.trips(2))
        assertEquals("رحلات", ArabicCount.trips(3))
        assertEquals("رحلة", ArabicCount.trips(39))
    }

    @Test fun theBoardSentenceReadsEnglishEndToEnd() {
        Strings.lang = "en"
        val sentence = TransitServicesChrome.tr(
            "{n} {trips} في المسار ده",
            mapOf("n" to "3", "trips" to TransitServicesChrome.tr(ArabicCount.trips(3))),
        )
        assertEquals("3 trips on this route", sentence)
    }
}
