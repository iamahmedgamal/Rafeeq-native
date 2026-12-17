package eg.rafeeq.app

import eg.rafeeq.app.i18n.ProductsSearchAssistantChrome
import eg.rafeeq.app.i18n.Strings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Products, search & assistant chrome dictionary: complete, clean English, same count as the web mirror. */
class ProductsSearchAssistantChromeTest {
    @Test fun dictionaryIsCompleteAndClean() {
        assertTrue("entries ${ProductsSearchAssistantChrome.en.size}", ProductsSearchAssistantChrome.en.size >= 289)
        val arabic = Regex("[\\u0600-\\u06FF]")
        for ((ar, en) in ProductsSearchAssistantChrome.en) {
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
            assertEquals("Boycott", ProductsSearchAssistantChrome.tr("مقاطعة"))
            assertEquals("Barcode: 6223", ProductsSearchAssistantChrome.tr("باركود: {code}", mapOf("code" to "6223")))
            Strings.lang = "ar"
            assertEquals("مقاطعة", ProductsSearchAssistantChrome.tr("مقاطعة"))
        } finally {
            Strings.lang = before
        }
    }
}
