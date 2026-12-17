package eg.rafeeq.app.worship.ui

import eg.rafeeq.app.worship.MushafPage
import eg.rafeeq.app.worship.PageAyah
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The text-run building and the offset-to-ayah mapping behind the verse long press. */
class AyahSheetTextTest {

    private fun page(vararg ayahs: Pair<Int, String>) = MushafPage(
        page = 2, juz = 1, surahNum = 2, surahName = "البقرة",
        ayahs = ayahs.mapIndexed { i, (n, text) -> PageAyah(n, 2, "البقرة", i + 1, text) }
    )

    @Test fun theRunIsByteIdenticalToThePlainJoinedString() {
        val (body, ranges) = ayahSheetText(page(1 to "أَحَدٌ", 2 to "صَمَدٌ"))
        // Ayah-end markers inside the Quran text keep Arabic-Indic digits.
        assertEquals("أَحَدٌ ﴿١﴾ صَمَدٌ ﴿٢﴾", body)
        assertEquals(2, ranges.size)
    }

    @Test fun everyAyahMapsBackFromItsWholeRange() {
        val (_, ranges) = ayahSheetText(page(1 to "أَحَدٌ", 2 to "صَمَدٌ", 3 to "لَمْ يَلِدْ"))
        ranges.forEachIndexed { i, r ->
            assertEquals(i, ayahAt(ranges, r.first))
            assertEquals(i, ayahAt(ranges, r.last))
        }
    }

    @Test fun aPressBetweenAyahsHitsNothing() {
        val (_, ranges) = ayahSheetText(page(1 to "أَحَدٌ", 2 to "صَمَدٌ"))
        assertNull(ayahAt(ranges, ranges[0].last + 1)) // the space between the ayahs
        assertNull(ayahAt(ranges, -1))
    }
}
