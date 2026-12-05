package eg.rafeeq.app.worship

import org.junit.Assert.assertEquals
import org.junit.Test

/** The card's repeat line in words, because a lone Latin digit inside Arabic copy is the inconsistency we removed
 *  from the reader's copy. */
class DhikrCardLabelTest {
    @Test fun oneIsWords() = assertEquals("تُقرأ مرة واحدة", DhikrCardImage.repeatLabel(1))
    @Test fun twoIsTheDual() = assertEquals("تُقرأ مرتين", DhikrCardImage.repeatLabel(2))
    @Test fun threeToTenTakeThePlural() {
        assertEquals("تُقرأ ٣ مرات", DhikrCardImage.repeatLabel(3))
        assertEquals("تُقرأ ٧ مرات", DhikrCardImage.repeatLabel(7))
        assertEquals("تُقرأ ١٠ مرات", DhikrCardImage.repeatLabel(10))
    }
    @Test fun aboveTenTakesTheSingular() = assertEquals("تُقرأ ١٠٠ مرة", DhikrCardImage.repeatLabel(100))
    @Test fun zeroReadsAsOnce() = assertEquals("تُقرأ مرة واحدة", DhikrCardImage.repeatLabel(0))
}
