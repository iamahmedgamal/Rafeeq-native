package eg.rafeeq.app

import eg.rafeeq.app.i18n.CommunityChrome
import eg.rafeeq.app.i18n.Strings
import eg.rafeeq.app.i18n.VaultChrome
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Community and vault chrome dictionaries: the two of the eight with no
 * coverage test at all (found 2026-12-17), so a leaked Arabic value or an
 * invented placeholder would have shipped silently. Same checks as the
 * other chrome tests.
 */
class CommunityVaultChromeTest {
    @Test fun dictionariesAreClean() {
        assertTrue("community entries ${CommunityChrome.en.size}", CommunityChrome.en.size >= 336)
        assertTrue("vault entries ${VaultChrome.en.size}", VaultChrome.en.size >= 285)
        val arabic = Regex("[\\u0600-\\u06FF]")
        for (dict in listOf(CommunityChrome.en, VaultChrome.en)) {
            for ((ar, en) in dict) {
                assertTrue("Arabic leaked into English value for: $ar", !arabic.containsMatchIn(en))
                assertTrue("empty English for: $ar", en.isNotBlank())
                val arPh = Regex("\\{(\\w+)\\}").findAll(ar).map { it.groupValues[1] }.toSet()
                for (m in Regex("\\{(\\w+)\\}").findAll(en)) {
                    assertTrue("invented placeholder ${m.value}: $ar", m.groupValues[1] in arPh)
                }
            }
        }
    }

    @Test fun trFollowsChosenLanguage() {
        val before = Strings.lang
        try {
            Strings.lang = "en"
            assertEquals("Cancel", CommunityChrome.tr("إلغاء"))
            assertEquals("Start a new lock", VaultChrome.tr("ابدأ قفل جديد"))
            Strings.lang = "ar"
            assertEquals("إلغاء", CommunityChrome.tr("إلغاء"))
            assertEquals("ابدأ قفل جديد", VaultChrome.tr("ابدأ قفل جديد"))
        } finally {
            Strings.lang = before
        }
    }
}
