package eg.rafeeq.app

import eg.rafeeq.app.search.SearchIndex
import eg.rafeeq.app.search.SearchItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchEgyptianPhrasingTest {
    private val items = listOf(
        SearchItem("الخدمات", "جواز السفر", "استخراج وتجديد", "service:passport"),
        SearchItem("الخدمات", "بدل فاقد بطاقة الرقم القومي", "", "service:id-lost"),
        SearchItem("المواصلات", "محطة شبرا الخيمة", "", "transit:metro"),
        SearchItem("المواصلات", "محطة شبين القناطر", "", "transit:shibin"),
    )
    private fun targets(q: String) = SearchIndex.search(q, items).groups.flatMap { it.items }.map { it.target }

    @Test fun fillerWordsAreDroppedWhenTheLiteralSearchFindsNothing() {
        assertTrue("service:id-lost" in targets("عايز اطلع بدل فاقد"))
        assertTrue("transit:metro" in targets("فين محطة شبرا"))
    }

    @Test fun oneSlipOrLookalikeLetterStillFindsTheRow() {
        assertTrue("service:passport" in targets("جوزا السفر"))
        assertTrue("service:passport" in targets("جواز السفار"))
        assertTrue("transit:metro" in targets("محطه شبرى الخيمه"))
    }

    @Test fun aStationQueryNeverBorrowsTheOtherStationsRows() {
        assertEquals(listOf("transit:metro"), targets("فين محطة شبرا"))
        assertEquals(listOf("transit:shibin"), targets("فين محطة شبين"))
        assertEquals(listOf("transit:shibin"), targets("محطه شبين القناطير"))
    }

    @Test fun anExactHitIsNeverReplacedByTheFallbacks() {
        assertEquals(listOf("service:passport"), targets("جواز"))
    }

    @Test fun nonsenseStaysEmpty() {
        assertFalse(SearchIndex.search("زززززز", items).groups.isNotEmpty())
        assertTrue(SearchIndex.withinOneEdit("passport", "pasport"))
        assertFalse(SearchIndex.withinOneEdit("abc", "xyz"))
    }
}
