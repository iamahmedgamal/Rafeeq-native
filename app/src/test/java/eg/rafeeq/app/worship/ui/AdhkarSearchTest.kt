package eg.rafeeq.app.worship.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plain typing must match the vocalised adhkar texts. */
class AdhkarSearchTest {

    @Test fun stripsTashkeel() {
        assertEquals("اللهم", normalizeArabicSearch("اللَّهُمَّ"))
        assertEquals("سبحان الله وبحمده", normalizeArabicSearch("سُبْحَانَ اللَّهِ وَبِحَمْدِهِ"))
    }

    @Test fun unifiesLetterForms() {
        assertEquals("اني اسالك", normalizeArabicSearch("إِنِّي أَسْأَلُكَ"))
        assertEquals("ايه الكرسي", normalizeArabicSearch("آية الكرسي"))
    }

    @Test fun plainQueryIsContainedInVocalisedText() {
        val text = normalizeArabicSearch("اللَّهُمَّ إِنِّي أَسْأَلُكَ عِلْمًا نَافِعًا")
        assertTrue(text.contains(normalizeArabicSearch("اللهم اني اسالك")))
    }
}
