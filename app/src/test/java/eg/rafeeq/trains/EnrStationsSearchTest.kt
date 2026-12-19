package eg.rafeeq.trains

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Station-picker search: hamza/ة/ى spellings and split words must find the
 * catalogue's unaccented names (Ahmed's screenshot review, 2026-12-17).
 */
class EnrStationsSearchTest {

    @Test fun splitAndHamzaSpellingsFindStations() {
        assertEquals(listOf("ابوتشت"), EnrStations.search("أبو تشت").map { it.ar })
        assertEquals(listOf("ادفو"), EnrStations.search("إدفو").map { it.ar })
        assertEquals(listOf("اسنا"), EnrStations.search("إسنا").map { it.ar })
        assertEquals(listOf("اسوان"), EnrStations.search("أسوان").map { it.ar })
        assertEquals(listOf("القاهره"), EnrStations.search("القاهرة").map { it.ar })
        assertEquals(listOf("كوم امبو"), EnrStations.search("كومأمبو").map { it.ar })
    }

    @Test fun blankQueryListsBookableAndUnknownFindsNothing() {
        assertEquals(39, EnrStations.search("").size)
        assertTrue(EnrStations.search("xyz").isEmpty())
        assertTrue(EnrStations.search("شبرا").isEmpty())
    }
}
