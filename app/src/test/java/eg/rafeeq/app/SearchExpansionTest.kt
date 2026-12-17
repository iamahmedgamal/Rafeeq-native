package eg.rafeeq.app

import eg.rafeeq.app.search.SearchIndex
import eg.rafeeq.app.search.SearchItems
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchExpansionTest {
    private val transit = """
        {"PUBLIC_BUSES":[{"no":"نقل جماعي 1","from":"المظلات","to":"التجمع الأول","route":"المظلات – روكسي – التجمع الأول"}],
         "MICROBUS_HUBS":[{"hub":"موقف رمسيس","city":"القاهرة","routes":["الهرم وفيصل"]}],
         "LRT_AND_MONORAIL":[{"id":"lrt","name":"x","stations":[{"name":"عدلي منصور"}]}],
         "BRT_ROUTE":{"stations":["بهتيم"]}}
    """.trimIndent()

    @Test fun emergencyNumbersAreSearchableByNameAndNumber() {
        val items = SearchItems.emergencyItems()
        assertTrue(items.any { it.title == "النجدة 122" && it.target == "emergency" })
        val byNumber = SearchIndex.search("122", items)
        assertEquals("الطوارئ", byNumber.groups.first().name)
        assertTrue(SearchIndex.search("اسعاف", items).groups.isNotEmpty())
    }

    @Test fun transitEntriesLandOnTheirOwnSubTab() {
        val items = SearchItems.transitItems(transit)
        assertTrue(items.any { it.title.startsWith("أتوبيس نقل جماعي 1") && it.target == "transit:buses" })
        assertTrue(items.any { it.title == "موقف رمسيس" && it.target == "transit:stands" })
        assertTrue(items.any { it.title == "محطة عدلي منصور" && it.target == "transit:lrt" })
        assertTrue(items.any { it.title == "محطة بهتيم" && it.target == "transit:brt" })
        // Section rows: the word itself opens the section.
        assertTrue(SearchIndex.search("ميكروباص", items).groups.flatMap { it.items }
            .any { it.target == "transit:stands" })
        assertTrue(SearchIndex.search("ترددي", items).groups.flatMap { it.items }
            .any { it.target == "transit:brt" })
        // A bus stop name inside the route finds the bus via keywords.
        assertTrue(SearchIndex.search("روكسي", items).groups.flatMap { it.items }
            .any { it.target == "transit:buses" })
    }

    @Test fun brokenTransitJsonIsEmptyNotCrash() {
        assertTrue(SearchItems.transitItems("not json").isEmpty())
        assertTrue(SearchItems.transitItems(null).isNotEmpty()) // section rows still open their tabs
    }
}
