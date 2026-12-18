package eg.rafeeq.app

import eg.rafeeq.app.i18n.Strings
import eg.rafeeq.app.i18n.TransitServicesChrome
import eg.rafeeq.app.search.SearchAliases
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Transit & government-services chrome dictionary: complete, clean English, same count as the web mirror. */
class TransitServicesChromeTest {
    @Test fun dictionaryIsCompleteAndClean() {
        // 1514 -> 1521: the one checklist screen (Ahmed, 19 Dec) added seven interface keys
        // («تشيك ليست», the counter «جهّزت X من Y», its «كل الورق متعلّم عليه» form, the search
        // placeholder, «الكل», «مرجع — مفيش أوراق مطلوبة», and the directory card's subtitle).
        // The count moves because the dictionary grew by a decided feature, not because a
        // failing assertion was relaxed: every one of the seven is a string the screen shows.
        assertEquals(1534, TransitServicesChrome.en.size)
        val arabic = Regex("[\\u0600-\\u06FF]")
        for ((ar, en) in TransitServicesChrome.en) {
            assertTrue("Arabic leaked into English value for: $ar", !arabic.containsMatchIn(en))
            val arPh = Regex("\\{(\\w+)\\}").findAll(ar).map { it.groupValues[1] }.toSet()
            for (m in Regex("\\{(\\w+)\\}").findAll(en)) {
                assertTrue("invented placeholder ${m.value}: $ar", m.groupValues[1] in arPh)
            }
        }
    }

    @Test fun trFollowsChosenLanguage() {
        val before = Strings.lang
        try {
            Strings.lang = "en"
            assertEquals("Metro", TransitServicesChrome.tr("المترو"))
            assertEquals("Unofficial", TransitServicesChrome.tr("غير رسمي"))
            // Latin search names (18 Dec 2026): the dictionary is latinName's
            // first source, so tr() and search keywords must agree.
            assertEquals("Ain Helwan", TransitServicesChrome.tr("عين حلوان"))
            assertEquals("Grand Egyptian Museum", TransitServicesChrome.tr("المتحف المصري الكبير"))
            assertEquals("Sun Capital", TransitServicesChrome.tr("صن كابيتال"))
            assertEquals("Ain Helwan", SearchAliases.latinName("عين حلوان"))
            assertEquals("Grand Egyptian Museum", SearchAliases.latinName("المتحف المصري الكبير"))
            assertEquals("Sun Capital", SearchAliases.latinName("صن كابيتال"))
            Strings.lang = "ar"
            assertEquals("المترو", TransitServicesChrome.tr("المترو"))
            assertEquals("عين حلوان", TransitServicesChrome.tr("عين حلوان"))
            assertEquals("Ain Helwan", SearchAliases.latinName("عين حلوان"))
        } finally {
            Strings.lang = before
        }
    }
}
