package eg.rafeeq.app

import eg.rafeeq.app.search.SearchIndex
import eg.rafeeq.app.search.SearchItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchNormTest {
    @Test fun colloquialAndTyposNormalize() {
        assertEquals(SearchIndex.norm("بطاقة"), SearchIndex.norm("بطاقه"))
        assertEquals(SearchIndex.norm("الرخصة"), SearchIndex.norm("رخصة"))
        val items = listOf(SearchItem("الخدمات", "بدل فاقد رخصة القيادة", "", "services:lost-driving-license"))
        val r = SearchIndex.search("الرخص", items, aliases = eg.rafeeq.app.search.SearchAliases.MAP)
        assertTrue(r.groups.flatMap { it.items }.isNotEmpty())
    }
}
