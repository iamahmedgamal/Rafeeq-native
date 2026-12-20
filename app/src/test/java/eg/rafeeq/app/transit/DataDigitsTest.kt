package eg.rafeeq.app.transit

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * Ahmed's digits rule (26 Nov 20:18, /memory/knowledge/decisions/rafeeq-product-decisions.md): no Arabic-Indic
 * numerals anywhere in the app except the Quran text inside the Mushaf. The data files still carry them —
 * 42-trains-result showed «قطار ٣٠٢٣» beside a Latin time on 20 Dec — so the transit data layer normalises every
 * string it hands out, and this pins that it does.
 */
class DataDigitsTest {

    @Test fun aTrainNumberFromTheDataComesOutInWesternDigits() {
        assertEquals("3023", T.str("٣٠٢٣"))
    }

    @Test fun aFareWrittenInArabicIndicStillParsesAsANumber() {
        // Before this, toDoubleOrNull() on «٩٠» returned null and the fare read as NaN — no price at all.
        assertEquals(90.0, T.number("٩٠"), 0.0)
    }

    @Test fun aWholeLabelKeepsItsWordsAndLosesOnlyTheDigits() {
        assertEquals("تكييف درجة تالتة 90 ج.م", T.str("تكييف درجة تالتة ٩٠ ج.م"))
    }

    @Test fun westernDigitsAreLeftExactlyAsTheyAre() {
        assertEquals("قطار 3023", T.str("قطار 3023"))
    }
}
