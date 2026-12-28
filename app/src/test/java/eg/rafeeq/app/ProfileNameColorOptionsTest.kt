package eg.rafeeq.app

import eg.rafeeq.app.i18n.Strings
import eg.rafeeq.app.profile.AppThemes
import eg.rafeeq.app.profile.profileNameColorOptions
import org.junit.Assert.assertEquals
import org.junit.Test

class ProfileNameColorOptionsTest {
    @Test fun labelsFollowLanguageWithoutChangingStoredIdsOrHexValues() {
        val before = Strings.lang
        try {
            val arabic = listOf("افتراضي", "ذهبي ملكي", "زمردي النيل", "ياقوتي سماوي", "عنابي دافئ", "بنفسجي ملكي")
            val english = listOf("Default", "Royal Gold", "Nile Emerald", "Sky Ruby", "Warm Burgundy", "Royal Violet")
            val stable = AppThemes.nameColors.map { it.id to it.hex }
            // Starting in English used to freeze the lazy list there for the process lifetime.
            for ((lang, expected) in listOf("en" to english, "ar" to arabic, "en" to english, "ar" to arabic)) {
                Strings.lang = lang
                val options = profileNameColorOptions()
                assertEquals(expected, options.map { it.label })
                assertEquals(stable, options.map { it.id to it.hex })
            }
            // The generated canonical dataset itself must never be translated or mutated.
            assertEquals(arabic, AppThemes.nameColors.map { it.label })
        } finally {
            Strings.lang = before
        }
    }
}
