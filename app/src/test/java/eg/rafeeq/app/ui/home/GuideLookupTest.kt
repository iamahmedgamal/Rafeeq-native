package eg.rafeeq.app.ui.home

import eg.rafeeq.app.search.SearchIndex
import eg.rafeeq.app.search.SearchItem
import org.junit.Assert.assertEquals
import org.junit.Test

class GuideLookupTest {
    @Test fun searchNormalizesPhoneKeyboards() {
        val row = SearchItem("المدارس", "مدرسة 15 مايو", "", "schools")
        for (text in listOf("مدرسه ١٥", "مَـدْرسة ۱۵", "مدرسة   15")) {
            assertEquals(row, SearchIndex.search(text, listOf(row)).groups.single().items.single())
        }
    }
}
