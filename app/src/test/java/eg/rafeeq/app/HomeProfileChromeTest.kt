package eg.rafeeq.app

import eg.rafeeq.app.i18n.HomeProfileChrome
import eg.rafeeq.app.i18n.Strings
import eg.rafeeq.app.profile.ProfileStaticCopy
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Home + profile dictionary wired at call sites: complete, clean English, same count as web mirror. */
class HomeProfileChromeTest {
    @Test fun dictionaryIsCompleteAndClean() {
        // 701 -> 727: the section guides (19 Dec) are rendered through tr() at the render site,
        // so their 26 interface strings joined this dictionary. 728 -> 727: «تأكد من رفع صوت الموبايل.» went with
        // the duplicate it was — the sound-failure line now says both halves once (Muse removal list). The
        // cleanliness checks below still run over every entry.
        assertEquals(727, HomeProfileChrome.en.size)
        val arabic = Regex("[\\u0600-\\u06FF]")
        for ((ar, en) in HomeProfileChrome.en) {
            assertTrue("Arabic leaked into English value for: $ar", !arabic.containsMatchIn(en))
            assertTrue("empty English for: $ar", en.isNotBlank())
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
            assertEquals("Home", HomeProfileChrome.tr("الرئيسية"))
            assertEquals("Page 12", HomeProfileChrome.tr("صفحة {page}", mapOf("page" to 12)))
            Strings.lang = "ar"
            assertEquals("الرئيسية", HomeProfileChrome.tr("الرئيسية"))
        } finally {
            Strings.lang = before
        }
    }

    @Test fun privacyCopyMatchesAllowBackupFalse() {
        val text = ProfileStaticCopy.PRIVACY_SECTIONS_PLAY.flatMap { it.paragraphs }.joinToString("\n")
        assertTrue("no Google automatic-backup copy claim", !text.contains("ممكن تتحفظ نسخة مشفرة في النسخة الاحتياطية بتاعة جوجل"))
        assertTrue(text.contains("مفيش نسخة منها في النسخة الاحتياطية التلقائية بتاعة جوجل"))
        assertTrue(HomeProfileChrome.en.keys.none { it.contains("ورعاية الأسرة") })
        assertTrue(HomeProfileChrome.en.values.none { it.contains("family care") })
    }
}
