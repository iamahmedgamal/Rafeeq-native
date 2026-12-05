package eg.rafeeq.app.worship

import eg.rafeeq.app.worship.ui.LISTEN_HELP
import eg.rafeeq.app.worship.ui.LISTEN_TITLE
import eg.rafeeq.app.worship.ui.stepSurah
import eg.rafeeq.app.worship.ui.surahLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Worship.jsx:1509-1518. The listening card's copy and its two end-of-list rules. */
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

    @Test fun theCardCopyIsLegacys() {
        assertEquals("استماع للقرآن بدون فتح المصحف", LISTEN_TITLE)
        assertEquals("اختر القارئ والسورة، وتنتقل للسورة التالية تلقائياً.", LISTEN_HELP)
    }
}
