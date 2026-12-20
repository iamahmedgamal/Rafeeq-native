package eg.rafeeq.app.products

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * The letter(s) a product with no photo shows. The site's BrandMark draws the first two letters; the app drew one,
 * so the same product looked different in the two places (main, 20 Dec: «لو التطبيق بيرسم حاجة تانية، يبقى الموقع
 * والتطبيق هيبانوا مختلفين لنفس المنتج»).
 */
class ProductInitialsTest {

    @Test
    fun arabicNameTakesItsFirstTwoLetters() {
        assertEquals("جه", ProductImageLogic.initials("جهينة"))
    }

    @Test
    fun latinNameTakesItsFirstTwoLetters() {
        assertEquals("Ab", ProductImageLogic.initials("Abu auf"))
    }

    @Test
    fun surroundingSpaceDoesNotBecomeALetter() {
        assertEquals("جه", ProductImageLogic.initials("  جهينة  "))
    }

    @Test
    fun aOneLetterNameGivesThatOneLetter() {
        assertEquals("3", ProductImageLogic.initials("3"))
    }

    @Test
    fun anEmptyNameGivesTheQuestionMark() {
        assertEquals("؟", ProductImageLogic.initials("   "))
        assertEquals("؟", ProductImageLogic.initials(null))
    }
}
