package eg.rafeeq.app.i18n

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The twelve month names, the two dictionaries that must cover them, and the one formatter that translates.
 *
 * The bug this pins: a hand-copied month list in TransitLogic lost its `tr()` call, so transit dates printed
 * «12 يناير 2026» in the English build while expenses printed «12 January 2026». The names are shared now and
 * the translation lives inside [GregorianMonths.dateAr], so a caller cannot forget it.
 */
class GregorianMonthsTest {

    private val before = Strings.lang

    @After fun restoreLanguage() {
        Strings.lang = before
    }

    @Test fun twelveNamesJanuaryFirst() {
        assertEquals(12, GregorianMonths.ARABIC.size)
        assertEquals("يناير", GregorianMonths.of(1))
        assertEquals("ديسمبر", GregorianMonths.of(12))
        assertNull("no thirteenth month", GregorianMonths.of(13))
        assertNull(GregorianMonths.of(0))
        assertEquals("no name may appear twice", 12, GregorianMonths.ARABIC.toSet().size)
    }

    @Test fun bothDictionariesTranslateEveryMonth() {
        for (name in GregorianMonths.ARABIC) {
            assertTrue("ExpensesChrome has no English for $name", ExpensesChrome.en.containsKey(name))
            assertTrue("WorshipChrome has no English for $name", WorshipChrome.en.containsKey(name))
        }
    }

    @Test fun theDateFormatterTranslatesInBothLanguages() {
        Strings.lang = "en"
        assertEquals("12 January 2026", GregorianMonths.dateAr(12, 1, 2026))
        assertEquals("9 December 2026", GregorianMonths.dateAr(9, 12, 2026))
        Strings.lang = "ar"
        assertEquals("12 يناير 2026", GregorianMonths.dateAr(12, 1, 2026))
    }

    @Test fun aMonthThatIsNotAMonthIsAnsweredWithNull() {
        assertNull("the caller keeps its own as-it-is rule", GregorianMonths.dateAr(1, 13, 2026))
        assertNull(GregorianMonths.dateAr(1, 0, 2026))
    }
}
