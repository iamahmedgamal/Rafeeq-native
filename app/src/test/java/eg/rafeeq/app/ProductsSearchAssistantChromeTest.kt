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
            assertEquals("Boycotted", ProductsSearchAssistantChrome.tr("مقاطعة"))
            assertEquals(
                "Boycotted 211",
                ProductsSearchAssistantChrome.tr("مقاطعة {count}", mapOf("count" to "211")),
            )
            assertEquals("Not boycotted", ProductsSearchAssistantChrome.tr("مش في قائمة المقاطعة"))
            assertEquals(
                "Not boycotted 164",
                ProductsSearchAssistantChrome.tr("مش مقاطعة {count}", mapOf("count" to "164")),
            )
            assertEquals(
                "Not on the boycott list — not confirmed 6189",
                ProductsSearchAssistantChrome.tr(
                    "مش في قائمة المقاطعة — غير مؤكد {count}",
                    mapOf("count" to "6189"),
                ),
            )
            assertEquals(
                "Scan the barcode with the camera",
                ProductsSearchAssistantChrome.tr("امسح الباركود بالكاميرا"),
            )
            assertEquals(
                "Or type the barcode numbers",
                ProductsSearchAssistantChrome.tr("أو اكتب أرقام الباركود"),
            )
            assertEquals(
                "Search by barcode",
                ProductsSearchAssistantChrome.tr("ابحث بالباركود"),
            )
            assertEquals("Barcode: 6223", ProductsSearchAssistantChrome.tr("باركود: {code}", mapOf("code" to "6223")))
            Strings.lang = "ar"
            assertEquals("مقاطعة", ProductsSearchAssistantChrome.tr("مقاطعة"))
        } finally {
            Strings.lang = before
        }
    }
}
