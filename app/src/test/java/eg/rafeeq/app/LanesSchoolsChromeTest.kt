package eg.rafeeq.app

import eg.rafeeq.app.i18n.LanesChrome
import eg.rafeeq.app.i18n.SchoolsChrome
import eg.rafeeq.app.i18n.Strings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The two dictionaries the evening audit asked for (Muse, 2026-12-17): the bill calculator,
 * contact, today's card and the offline notice, and the schools directory with its wizard.
 * Same contract as the other chrome tests: complete, no Arabic in an English value, no invented
 * placeholder, and Arabic untouched when the chosen language is Arabic.
 */
class LanesSchoolsChromeTest {
    private val arabic = Regex("[\\u0600-\\u06FF]")

    private fun check(map: Map<String, String>, least: Int, name: String) {
        assertTrue("$name entries ${map.size}", map.size >= least)
        for ((ar, en) in map) {
            assertFalse("Arabic leaked into English value for: $ar", arabic.containsMatchIn(en))
            val arPh = Regex("\\{(\\w+)\\}").findAll(ar).map { it.groupValues[1] }.toSet()
            for (m in Regex("\\{(\\w+)\\}").findAll(en)) {
                assertTrue("invented placeholder ${m.value}: $ar", m.groupValues[1] in arPh)
            }
        }
    }

    @Test fun bothDictionariesAreCompleteAndClean() {
        check(LanesChrome.en, 110, "lanes")
        check(SchoolsChrome.en, 110, "schools")
    }

    @Test fun englishAndArabicBothRoundTrip() {
        val before = Strings.lang
        try {
            Strings.lang = "en"
            assertEquals("Bill calculator", LanesChrome.tr("حاسبة الفواتير"))
            assertEquals("Usage ({amount} {unit})", LanesChrome.tr("الاستهلاك ({amount} {unit})"))
            assertEquals("No internet right now. The essentials work from what's saved on your phone.",
                LanesChrome.tr("مفيش نت دلوقتي. الأساسيات شغالة من المحفوظ على موبايلك."))
            assertEquals("Schools directory", SchoolsChrome.tr("دليل المدارس"))
            assertEquals("1 school", "1 " + SchoolsChrome.tr("مدرسة"))
            Strings.lang = "ar"
            assertEquals("حاسبة الفواتير", LanesChrome.tr("حاسبة الفواتير"))
            assertEquals("دليل المدارس", SchoolsChrome.tr("دليل المدارس"))
        } finally {
            Strings.lang = before
        }
    }
}
