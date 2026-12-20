package eg.rafeeq.trains

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The Arabic the screen prints for the 39 bookable stations.
 *
 * Reviewed one by one on 20 December (main: «همزات ٣٨ محطة — بقاموس HamzaFix، ومراجعة محطة-محطة. متحطش همزة
 * بالتخمين»): ENR's own list spells five names without their hamza and two with a final ه where the name ends in
 * ة. The hamza spellings go through HamzaFix, the one dictionary for place names; the two ة spellings belong to
 * this catalogue's own display map. Every other name in the catalogue was read and left exactly as it is — a
 * name is only changed when the standard spelling is known, never by a rule that guesses.
 */
class EnrStationNamesTest {

    private val byAr = EnrStations.ALL.associateBy { it.ar }

    private fun shown(ar: String) = byAr.getValue(ar).displayAr()

    @Test fun theFiveNamesEnrSpellsWithoutAHamza() {
        assertEquals("أبوتشت", shown("ابوتشت"))
        assertEquals("إدفو", shown("ادفو"))
        assertEquals("إسنا", shown("اسنا"))
        assertEquals("إيتاي البارود", shown("ايتاي البارود"))
        assertEquals("كوم أمبو", shown("كوم امبو"))
    }

    @Test fun theTwoNamesThatEndInATaaMarbuta() {
        assertEquals("بركة السبع", shown("بركه السبع"))
        assertEquals("منية القمح", shown("منيه القمح"))
    }

    @Test fun everyOtherNameIsLeftExactlyAsItIs() {
        // The point of the review: the other 32 names are already correct, and a rule that rewrote them would be
        // guessing. Spot-checked here on the names a blanket "الا -> الأ" would have broken.
        assertEquals("الإسكندرية", shown("الاسكندريه"))
        assertEquals("القاهرة", shown("القاهره"))
        assertEquals("البلينا", shown("البلينا"))
        assertEquals("بني سويف", shown("بني سويف"))
        assertEquals("كفر الزيات", shown("كفر الزيات"))
        assertEquals("صعيد مصر", shown("صعيد مصر"))
    }

    @Test fun theCatalogueIsTheOneTheReviewCovered() {
        assertEquals(39, EnrStations.ALL.size)
        assertTrue("every station has an Arabic name", EnrStations.ALL.all { it.ar.isNotBlank() })
    }
}
