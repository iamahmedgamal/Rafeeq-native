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
        val items = listOf(SearchItem("الخدمات", "بدل فاقد رخصة القيادة", "", "service:lost-driving-license"))
        val r = SearchIndex.search("الرخص", items, aliases = eg.rafeeq.app.search.SearchAliases.MAP)
        assertTrue(r.groups.flatMap { it.items }.isNotEmpty())
    }

    @Test fun englishFindsProperNamesByLatinKeywords() {
        val aliases = eg.rafeeq.app.search.SearchAliases
        // Helwan comes from the app's own dictionary entry, not a guess.
        assertEquals("Helwan", aliases.latinName("حلوان"))
        val items = listOf(
            SearchItem("المواصلات", "محطة حلوان", "مترو الأنفاق", "transit",
                "metro station محطة مترو ${aliases.latinName("حلوان")}"),
            SearchItem("المواصلات", "أسوان", "محطة قطار", "transit",
                "train station محطة قطار aswan"),
            SearchItem("المصحف", "عبدالرحمن السديس", "القارئ", "worship",
                "reciter reader quran recitation قارئ تلاوة " +
                    aliases.reciterKeywords("ar.sudais", "https://cdn.mp3quran.net/audio/abdulrahman-sudais/r1")),
        )
        fun titles(query: String) =
            SearchIndex.search(query, items, aliases = aliases.MAP).groups.flatMap { it.items }.map { it.title }
        assertTrue("محطة حلوان" in titles("Helwan"))
        assertTrue("محطة حلوان" in titles("helwan station"))
        assertTrue("أسوان" in titles("Aswan"))
        assertTrue("عبدالرحمن السديس" in titles("Reciter"))
        assertTrue("عبدالرحمن السديس" in titles("reader"))
        assertTrue("عبدالرحمن السديس" in titles("Sudais"))
    }

    @Test fun documentedLatinNamesCoverTransitProperNames() {
        val aliases = eg.rafeeq.app.search.SearchAliases
        // Metro, LRT/monorail/BRT and the three non-ENR train cities.
        assertTrue(aliases.latinName("عين حلوان").contains("Ain Helwan"))
        assertTrue(aliases.latinName("المتحف المصري الكبير").contains("Grand Egyptian Museum"))
        assertTrue(aliases.latinName("مدينة الفنون والثقافة").contains("Arts and Culture City"))
        assertTrue(aliases.latinName("صن كابيتال").contains("Sun Capital"))
        assertTrue(aliases.latinName("الإسماعيلية").contains("Ismailia"))
        assertTrue(aliases.latinName("مرسى مطروح").contains("Marsa Matrouh"))
        // Compound hub title: every documented place inside it contributes,
        // longest name first («زهراء المعادي» is not split into «المعادي»).
        val hub = aliases.latinName("موقف رمسيس (أحمد حلمي والسبتية)")
        assertTrue(hub.contains("Ramses"))
        assertTrue(hub.contains("Ahmed Helmy"))
        // Undocumented small place stays Arabic-only, never invented.
        assertEquals("", aliases.latinName("سبرباي"))
    }

    @Test fun latinQueryReachesArabicTitleWithoutLatinKeywords() {
        // «shubra» returned zero rows on e81d6757: bus/school/service rows
        // titled «شبرا» carry no Latin keywords, so the query itself must
        // expand through the documented Latin table.
        val items = listOf(
            eg.rafeeq.app.search.SearchItem("المواصلات", "أتوبيس ٣٠٢", "شبرا ← العباسية", "transit:buses", "اتوبيس نقل عام شبرا العباسية"),
            eg.rafeeq.app.search.SearchItem("المدارس", "مدرسة شبرا الثانوية", "دليل المدارس", "schools"),
        )
        val titles = eg.rafeeq.app.search.SearchIndex.search("shubra", items)
            .groups.flatMap { it.items }.map { it.title }
        assertTrue("مدرسة شبرا الثانوية" in titles)
    }
}
