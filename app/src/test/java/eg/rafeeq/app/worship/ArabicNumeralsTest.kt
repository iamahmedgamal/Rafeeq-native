package eg.rafeeq.app.worship

import org.junit.Assert.assertEquals
import org.junit.Test

/** The one place Western digits become Arabic-Indic ones, pinned so a screen cannot drift back. */
class ArabicNumeralsTest {
    @Test fun tasbihTargets() {
        assertEquals("٣٣", ArabicNumerals.of(33))
        assertEquals("١٠٠", ArabicNumerals.of(100))
        assertEquals("١٠٠٠", ArabicNumerals.of(1000))
    }

    @Test fun mixedTextKeepsItsWords() {
        assertEquals("هدف ٧", ArabicNumerals.of("هدف 7"))
        assertEquals("٠", ArabicNumerals.of(0))
    }
}
