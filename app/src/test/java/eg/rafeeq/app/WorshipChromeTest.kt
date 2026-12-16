package eg.rafeeq.app

import eg.rafeeq.app.i18n.Strings
import eg.rafeeq.app.i18n.WorshipChrome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Worship chrome dictionary: complete, clean English, same count as the web mirror. */
class WorshipChromeTest {
    @Test fun dictionaryIsCompleteAndClean() {
        assertTrue("entries ${WorshipChrome.en.size}", WorshipChrome.en.size >= 539)
        val arabic = Regex("[\\u0600-\\u06FF]")
        for ((ar, en) in WorshipChrome.en) {
            assertTrue("Arabic leaked into English value for: $ar", !arabic.containsMatchIn(en))
            val arPh = Regex("\\{(\\w+)\\}").findAll(ar).map { it.groupValues[1] }.toSet()
            for (m in Regex("\\{(\\w+)\\}").findAll(en)) {
                assertTrue("invented placeholder ${m.value}: $ar", m.groupValues[1] in arPh)
            }
        }
    }

    @Test fun trFollowsChosenLanguageAndFillsTemplates() {
        val before = Strings.lang
        try {
            Strings.lang = "en"
            assertEquals("Prayer times", WorshipChrome.tr("المواقيت"))
            assertEquals("Morning adhkar", WorshipChrome.tr("أذكار الصباح"))
            assertEquals("Page 293", WorshipChrome.tr("صفحة {n}", mapOf("n" to 293)))
            Strings.lang = "ar"
            assertEquals("المواقيت", WorshipChrome.tr("المواقيت"))
        } finally {
            Strings.lang = before
        }
    }
}
