package eg.rafeeq.app.worship

import org.junit.Assert.assertEquals
import org.junit.Test

/** The one place Western digits become Arabic-Indic ones, pinned so a screen cannot drift back. */
class ArabicNumeralsTest {
    @Test fun tasbihTargets() {
        assertEquals("33", ArabicNumerals.of(33))
        assertEquals("100", ArabicNumerals.of(100))
        assertEquals("1000", ArabicNumerals.of(1000))
    }

    @Test fun mixedTextKeepsItsWords() {
        assertEquals("هدف 7", ArabicNumerals.of("هدف 7"))
        assertEquals("0", ArabicNumerals.of(0))
    }
}
