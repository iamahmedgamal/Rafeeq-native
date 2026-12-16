package eg.rafeeq.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** The one place a number becomes Arabic-Indic digits. */
class ArabicDigitsTest {
    @Test fun ints() = assertEquals("604", ArabicDigits.of(604))
    @Test fun longs() = assertEquals("1234", ArabicDigits.of(1234L))
    @Test fun zeroIsWestern() = assertEquals("0", ArabicDigits.of(0))
    @Test fun rangesKeepTheirSeparators() = assertEquals("1-604", ArabicDigits.of("1-604"))
    @Test fun aSentenceKeepsItsWords() = assertEquals("صفحة 42 من 604", ArabicDigits.of("صفحة 42 من 604"))
    @Test fun theWorshipHelperDelegates() = assertEquals(ArabicDigits.of(7), eg.rafeeq.app.worship.ArabicNumerals.of(7))
    @Test fun dataTextNormalises() =
        assertEquals("برجر 8 قطع و75 جرام", ArabicDigits.latinDigits("برجر ٨ قطع و٧٥ جرام"))
    @Test fun persianDigitsNormalise() = assertEquals("9 ص", ArabicDigits.latinDigits("۹ ص"))
    @Test fun arabicDecimalAndPercentTravel() =
        assertEquals("4.7 مليون و56%", ArabicDigits.latinDigits("٤٫٧ مليون و٥٦٪"))
    @Test fun thousandsSeparatorTravels() =
        assertEquals("25,000 جنيه", ArabicDigits.latinDigits("٢٥٬٠٠٠ جنيه"))
    @Test fun wordsAndWesternDigitsUntouched() =
        assertEquals("شارع 75، حي الزهور", ArabicDigits.latinDigits("شارع 75، حي الزهور"))
}
