package eg.rafeeq.app.transit.bus

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

/**
 * The picker's place title. The regression this pins: Arabic mode printed «الجيزةnull» / «الإسكندريةnull»,
 * because `displayName + (if (en) … else null) ?: ""` appends the literal "null" (Kotlin's `String.plus(Any?)`)
 * whenever the English suffix is null — which in Arabic mode is always.
 */
class BusPlaceLabelTest {

    @Test fun arabicModeIsTheOperatorSpellingAndNothingElse() {
        assertEquals("الجيزة", busPlaceLabel("الجيزة", null, "ar"))
        assertEquals("الإسكندرية", busPlaceLabel("الإسكندرية", "Alexandria EG", "ar"))
        assertEquals("القاهرة", busPlaceLabel("القاهرة", "", "ar"))
    }

    @Test fun noLabelEverCarriesTheWordNull() {
        for (en in listOf(null, "", "   ", "Alexandria EG", "الجيزة")) {
            for (lang in listOf("ar", "en")) {
                assertFalse(
                    "lang=$lang en=$en produced ${busPlaceLabel("الجيزة", en, lang)}",
                    busPlaceLabel("الجيزة", en, lang).contains("null"),
                )
            }
        }
    }

    @Test fun englishModeAddsTheEnglishNameInBrackets() {
        assertEquals("الإسكندرية (Alexandria)", busPlaceLabel("الإسكندرية", "Alexandria EG", "en"))
        assertEquals("الجيزة (Giza)", busPlaceLabel("الجيزة", "Giza", "en"))
    }

    @Test fun aRepeatedOrMissingEnglishNameIsNotPrintedTwice() {
        assertEquals("الجيزة", busPlaceLabel("الجيزة", "الجيزة", "en"))
        assertEquals("الجيزة", busPlaceLabel("الجيزة", null, "en"))
        assertEquals("الجيزة", busPlaceLabel("الجيزة", "  ", "en"))
        assertEquals("الجيزة", busPlaceLabel("الجيزة", " EG ", "en"))
    }
}
