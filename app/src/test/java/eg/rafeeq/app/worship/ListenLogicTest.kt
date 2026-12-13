package eg.rafeeq.app.worship

import eg.rafeeq.app.worship.ui.LISTEN_HELP
import eg.rafeeq.app.worship.ui.LISTEN_TITLE
import eg.rafeeq.app.worship.ui.stepSurah
import eg.rafeeq.app.worship.ui.surahLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The listening card's short copy and its two end-of-list rules. */
class ListenLogicTest {

    @Test fun previousFromTheFirstSurahGoesToTheLast() {
        assertEquals(114, stepSurah(1, -1))
    }

    @Test fun nextFromTheLastSurahGoesToTheFirst() {
        assertEquals(1, stepSurah(114, 1))
    }

    @Test fun theMiddleStepsOneAtATime() {
        assertEquals(2, stepSurah(1, 1))
        assertEquals(113, stepSurah(114, -1))
        assertEquals(50, stepSurah(49, 1))
    }

    @Test fun onlyTheNumberIsIsolatedSoItStaysOnTheRight() {
        val label = surahLabel(2, "البقرة")
        // The isolate closes right after the digits: the name is outside it, so RTL keeps the number first.
        assertEquals("\u20662\u2069. البقرة", label)
        assertTrue(label.startsWith("\u2066"))
        assertTrue(label.indexOf("\u2069") < label.indexOf("البقرة"))
    }

    @Test fun theCardCopyIsShort() {
        assertEquals("استماع للقرآن", LISTEN_TITLE)
        assertEquals("اختر القارئ والسورة.", LISTEN_HELP)
    }
}
