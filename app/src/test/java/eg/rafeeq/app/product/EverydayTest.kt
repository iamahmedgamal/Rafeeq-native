package eg.rafeeq.app.product

import eg.rafeeq.app.search.*
import eg.rafeeq.app.assistant.*
import org.junit.Assert.*
import org.junit.Test

class EverydayTest {
    @Test fun quickEntryNeedsAnUnambiguousExpense() {
        assertEquals("transport", Everyday.draft("سجّل ٢٠٠ جنيه مواصلات", true)?.category)
        assertEquals("food", Everyday.draft("80 غدا")?.category)
        assertEquals("home", Everyday.draft("250 فاتورة النت")?.category)
        assertEquals("15.50", Everyday.draft("١٥٫٥٠ بنزين")?.amount)
        assertNull(Everyday.draft("905 قطار", true))
        for (value in listOf("200", "0 taxi", "25.456 taxi", "100 غدا و 100 عشا", "-7 بنزين", "99999999 taxi"))
            assertNull(value, Everyday.draft(value))
    }
    @Test fun perDayIncludesTodayAndExcludesNextPayday() {
        assertEquals(33.33, Everyday.allowance(100.0, "2026-12-30", "2027-01-02")!!, .001)
        assertNull(Everyday.allowance(-1.0, "2026-12-30", "2027-01-02"))
    }
    @Test fun searchUsesOnlyAvailableRoutes() {
        fun hits(q: String, disabled: Set<String> = emptySet()) = QuickFind.enrich(
            SearchResult(q, emptyList(), emptyList()), emptyList(), disabled, null, emptyMap()
        ).groups.flatMap { it.items }.map { it.target }
        assertEquals(listOf("transit:trains:905"), hits("قطار ٩٠٥"))
        assertEquals(listOf("worship:resume"), hits("فين وقفت"))
        assertTrue(hits("صرفت كام", setOf("expenses")).isEmpty())
        assertTrue(hits("ميعاد المغرب", setOf("worship")).isEmpty())
        assertEquals(listOf("transit:unified-transport"), hits("عايز أسافر إسكندرية"))
        assertFalse(QuickFind.matchesTrain("905","1905","القاهرة"))
        assertTrue(QuickFind.matchesTrain("905","٩٠٥","القاهرة"))
    }
    @Test fun noInventedServiceTarget() {
        val data = AssistantData(emptyList(), listOf(ServiceBrief("id-lost","ID")), emptyList(), emptyList(), emptyList())
        assertEquals("id-lost", AssistantGuidance.serviceFor("بطاقتي ضاعت", data)?.id)
        assertNull(AssistantGuidance.serviceFor("ضاعت شنطتي", data))
        assertNull(AssistantGuidance.serviceFor("باسبور", data))
    }
}
