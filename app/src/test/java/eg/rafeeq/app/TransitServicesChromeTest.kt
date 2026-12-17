package eg.rafeeq.app

import eg.rafeeq.app.i18n.Strings
import eg.rafeeq.app.i18n.TransitServicesChrome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Transit & government-services chrome dictionary: complete, clean English, same count as the web mirror. */
class TransitServicesChromeTest {
    @Test fun dictionaryIsCompleteAndClean() {
        assertTrue("entries ${TransitServicesChrome.en.size}", TransitServicesChrome.en.size >= 1037)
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
            Strings.lang = "ar"
            assertEquals("المترو", TransitServicesChrome.tr("المترو"))
        } finally {
            Strings.lang = before
        }
    }
}
