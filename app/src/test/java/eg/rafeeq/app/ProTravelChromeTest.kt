package eg.rafeeq.app

import eg.rafeeq.app.i18n.ProTravelChrome
import eg.rafeeq.app.i18n.Strings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pro + travel/abroad + util-error chrome dictionary: complete, clean English, same count as the web mirror. */
class ProTravelChromeTest {
    @Test fun dictionaryIsCompleteAndClean() {
        assertTrue("entries ${ProTravelChrome.en.size}", ProTravelChrome.en.size >= 262)
        val arabic = Regex("[\\u0600-\\u06FF]")
        for ((ar, en) in ProTravelChrome.en) {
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
            assertEquals("Plans", ProTravelChrome.tr("الباقات"))
            assertEquals("Travel and money", ProTravelChrome.tr("سفر وفلوس"))
            assertEquals("You need 5 more points", ProTravelChrome.tr("ناقصك {points} نقطة", mapOf("points" to 5)))
            Strings.lang = "ar"
            assertEquals("الباقات", ProTravelChrome.tr("الباقات"))
        } finally {
            Strings.lang = before
        }
    }
}
