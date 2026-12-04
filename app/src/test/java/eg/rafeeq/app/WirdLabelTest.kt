package eg.rafeeq.app

import eg.rafeeq.app.ui.home.wirdResumeLabel
import org.junit.Assert.assertEquals
import org.junit.Test

/** Expected values follow utils/wirdResume.js wirdResumeLabel (cleanText(v,40) then the same-page audio suffix). */
class WirdLabelTest {
    @Test fun cases() {
        assertEquals("صفحة 12", wirdResumeLabel(12, null))
        assertEquals("صفحة 12", wirdResumeLabel(12, "   "))
        assertEquals("صفحة 12 · سورة الكهف", wirdResumeLabel(12, "الكهف"))
        assertEquals("صفحة 12 · سورة الكهف", wirdResumeLabel(12, "  الكهف  "))
        assertEquals("صفحة 12 · سورة الكهف", wirdResumeLabel(12, "الكهف\n"))
        // whitespace collapses before the 40-character cut
        val long = "س".repeat(45)
        assertEquals("صفحة 3 · سورة " + "س".repeat(40), wirdResumeLabel(3, long))
        // the audio ayah shows only when the saved audio is on the same page
        assertEquals("صفحة 12 · سورة الكهف · آخر تلاوة آية 5", wirdResumeLabel(12, "الكهف", 5, 12))
        assertEquals("صفحة 12 · سورة الكهف", wirdResumeLabel(12, "الكهف", 5, 11))
        assertEquals("صفحة 12 · سورة الكهف", wirdResumeLabel(12, "الكهف", 5, null))
        assertEquals("", wirdResumeLabel(0, "الكهف"))
    }
}
