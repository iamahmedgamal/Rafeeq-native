package eg.rafeeq.app

import androidx.compose.ui.graphics.Color
import eg.rafeeq.app.core.AppSettings
import eg.rafeeq.app.core.SessionWipe
import eg.rafeeq.app.storage.MemoryStore
import eg.rafeeq.app.ui.theme.NightModes
import eg.rafeeq.app.ui.theme.RafeeqThemes
import eg.rafeeq.app.ui.theme.cardFill
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Review items 15, 16 and 35: the app opens the way the phone is set, a choice a person makes sticks, and no light
 * theme paints a card #FFFFFF.
 *
 * The three are one decision, which is why they are tested together: the default decides what someone sees before
 * they choose, the wipe decides whether their choice survives, and the card token decides whether «فاتح» looks like
 * paper or like a blank sheet. Each test below names the failure it would catch in words, because the failure that
 * matters is the quiet one - an app that silently opens light, or a dark choice that is gone after a sign-out.
 */
class ThemeChoiceTest {

    @Test
    fun `a phone that has never chosen opens dark`() {
        val settings = AppSettings(MemoryStore())
        assertEquals("a fresh install opens dark; system stays an explicit option", NightModes.NIGHT, settings.mode)
    }

    @Test
    fun `an unknown stored value falls back to the dark default`() {
        val settings = AppSettings(MemoryStore(mapOf("theme" to "night")))
        assertEquals("«night» is not one of our modes, so the dark default decides", NightModes.NIGHT, settings.mode)
    }

    @Test
    fun `a saved choice is never changed by the default`() {
        for (mode in NightModes.ALL) {
            assertEquals("saved $mode must survive untouched", mode, AppSettings(MemoryStore(mapOf("theme" to mode))).mode)
        }
    }

    @Test
    fun `a chosen dark is still dark on the next launch`() {
        val store = MemoryStore()
        AppSettings(store).chooseMode(NightModes.NIGHT)
        assertEquals("the dark choice is written, so the next launch reads it back", NightModes.NIGHT, AppSettings(store).mode)
    }

    @Test
    fun `a chosen dark survives signing out`() {
        val store = MemoryStore(mapOf("theme" to NightModes.NIGHT, "rfq_app_theme" to "royal_gold", "rfq_haptic_level" to "heavy"))
        SessionWipe.signOut(store)
        assertEquals("signing out is not a display reset", NightModes.NIGHT, store.get("theme"))
        assertEquals("the colour theme is a display choice too", "royal_gold", store.get("rfq_app_theme"))
        assertEquals("the haptic level is the phone's, not the account's", "heavy", store.get("rfq_haptic_level"))
    }

    @Test
    fun `dark stays dark on a phone that is set to light`() {
        assertTrue("a pinned dark choice must beat a light phone", NightModes.isDark(NightModes.NIGHT, systemDark = false))
        assertTrue("AMOLED is a dark mode too", NightModes.isDark(NightModes.AMOLED, systemDark = false))
        assertFalse("a pinned light choice must beat a dark phone", NightModes.isDark(NightModes.LIGHT, systemDark = true))
    }

    @Test
    fun `the system mode asks the phone, in both directions`() {
        assertTrue("a dark phone makes the app dark", NightModes.isDark(NightModes.SYSTEM, systemDark = true))
        assertFalse("a light phone makes the app light", NightModes.isDark(NightModes.SYSTEM, systemDark = false))
        assertTrue("a missing value is the dark default, even on a light phone", NightModes.isDark(null, systemDark = false))
    }

    @Test
    fun `a light card is white, and it is never the page`() {
        // المواصفة اتغيّرت بقرار ميوز (21 Dec): «الخلفية #F4F7F6، والكروت بيضاء». قبل كده الكارت كان
        // هو ورقة الثيم نفسها — وده اللي خلى الخلفية والكارت لون واحد ومفيش عمق. الفحص بقى يحرس
        // الحاجتين: الكارت أبيض، ومش نفس لون الصفحة.
        for ((name, p) in RafeeqThemes.all) {
            val card = cardFill(p, dark = false)
            assertEquals("$name: a light card is white (Muse, 21 Dec)", Color(0xFFFFFFFF), card)
            assertNotEquals("$name: the card must part from the page", p.paper, card)
        }
    }

    @Test
    fun `the page is not the card in any theme`() {
        // نفس القرار: العمق بيجي من فرق اللون مش من إطار. لو الاتنين اتساووا، الشاشة بترجع مسطحة.
        for ((name, p) in RafeeqThemes.all) {
            assertNotEquals("$name: page and card must differ", p.paper, cardFill(p, dark = false))
        }
    }

    @Test
    fun `a dark card keeps the palette's dark card surface`() {
        for ((name, p) in RafeeqThemes.all) {
            assertEquals("$name: dark mode keeps night2, not the paper", p.night2, cardFill(p, dark = true))
        }
    }
}
