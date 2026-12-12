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
}
