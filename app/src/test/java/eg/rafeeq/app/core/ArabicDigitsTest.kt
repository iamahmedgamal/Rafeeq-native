package eg.rafeeq.app.core

import org.junit.Assert.assertEquals
import org.junit.Test

/** The one place a number becomes Arabic-Indic digits. */
class ArabicDigitsTest {
    @Test fun ints() = assertEquals("٦٠٤", ArabicDigits.of(604))
    @Test fun longs() = assertEquals("١٢٣٤", ArabicDigits.of(1234L))
    @Test fun zeroIsArabic() = assertEquals("٠", ArabicDigits.of(0))
    @Test fun rangesKeepTheirSeparators() = assertEquals("١-٦٠٤", ArabicDigits.of("1-604"))
    @Test fun aSentenceKeepsItsWords() = assertEquals("صفحة ٤٢ من ٦٠٤", ArabicDigits.of("صفحة 42 من 604"))
    @Test fun theWorshipHelperDelegates() = assertEquals(ArabicDigits.of(7), eg.rafeeq.app.worship.ArabicNumerals.of(7))
}
