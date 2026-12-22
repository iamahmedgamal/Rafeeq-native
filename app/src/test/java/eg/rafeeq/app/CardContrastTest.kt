package eg.rafeeq.app

import androidx.compose.ui.graphics.Color
import eg.rafeeq.app.ui.theme.RafeeqThemes
import eg.rafeeq.app.ui.theme.boycottFill
import eg.rafeeq.app.ui.theme.boycottText
import eg.rafeeq.app.ui.theme.calmCard
import eg.rafeeq.app.ui.theme.withDarkWash
import eg.rafeeq.app.ui.theme.calmCardAccent
import eg.rafeeq.app.ui.theme.calmCardMuted
import eg.rafeeq.app.ui.theme.calmCardText
import eg.rafeeq.app.ui.theme.cardSurface
import eg.rafeeq.app.ui.theme.contrastRatio
import eg.rafeeq.app.ui.theme.mutedText
import eg.rafeeq.app.ui.theme.selectedFill
import eg.rafeeq.app.ui.theme.selectedText
import eg.rafeeq.app.ui.theme.subtleText
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The contrast gate for the paper card (Instinct items 15, 17 and 20).
 *
 * The light card stopped being #FFFFFF, and a paper tone is darker than white, so every grey that was only just
 * passing on white lost margin: `subtleText` measured 4.76:1 on white and 4.41:1 on the classic paper, and a 60%
 * ink label went from 4.12:1 to 4.01:1. Neither shows up as "broken" in a screenshot - it reads as slightly faded -
 * which is exactly why it is measured here instead of being judged by eye.
 *
 * The rule this file holds: secondary and tertiary text on a card is at least 4.5:1, in every theme, on the card that
 * theme actually paints. The greys written as `copy(alpha = 0.62f / 0.65f)` were the first casualties - 65% ink
 * measures 4.30:1 on emerald_calm and 4.29:1 on warm_night - so those call sites take the muted token now and the
 * composite pattern is gone rather than guarded.
 */
class CardContrastTest {

    private fun fail(name: String, what: String, ratio: Float) =
        "$name: $what is ${"%.2f".format(ratio)}:1, under the 4.5:1 floor"

    @Test
    fun `secondary text on a light card is readable`() {
        for ((name, light) in RafeeqThemes.all) {
            val card = light.cardSurface
            val ratio = contrastRatio(light.mutedText, card)
            assertTrue(fail(name, "mutedText on the card", ratio), ratio >= 4.5f)
        }
    }

    @Test
    fun `tertiary text on a light card is readable`() {
        for ((name, light) in RafeeqThemes.all) {
            val card = light.cardSurface
            val ratio = contrastRatio(light.subtleText, card)
            assertTrue(fail(name, "subtleText on the card", ratio), ratio >= 4.5f)
        }
    }

    @Test
    fun `secondary and tertiary text on a dark card is readable`() {
        for ((name, light) in RafeeqThemes.all) {
            val dark = light.forDark().withDarkWash()
            val card = dark.cardSurface
            assertTrue(fail(name, "dark mutedText", contrastRatio(dark.mutedText, card)), contrastRatio(dark.mutedText, card) >= 4.5f)
            assertTrue(fail(name, "dark subtleText", contrastRatio(dark.subtleText, card)), contrastRatio(dark.subtleText, card) >= 4.5f)
        }
    }

    @Test
    fun `the chosen chip reads on its own wash`() {
        // Item 17: the chosen chip («مش في قائمة المقاطعة» filter / verdict). Its label and wash were called faded.
        for ((name, light) in RafeeqThemes.all) {
            for ((variant, p) in listOf("light" to light, "dark" to light.forDark().withDarkWash())) {
                val ratio = contrastRatio(p.selectedText, p.selectedFill)
                assertTrue(fail(name, "$variant selected label on its wash", ratio), ratio >= 4.5f)
            }
        }
    }

    @Test
    fun `the calm card reads in both themes`() {
        // The daily card / product placeholder: mint wash in both themes, so its
        // text tokens must not swap to the light night values.
        for ((name, light) in RafeeqThemes.all) {
            for ((variant, p) in listOf("light" to light, "dark" to light.forDark().withDarkWash())) {
                assertTrue(fail(name, "$variant calmCardText", contrastRatio(p.calmCardText, p.calmCard)),
                    contrastRatio(p.calmCardText, p.calmCard) >= 4.5f)
                assertTrue(fail(name, "$variant calmCardMuted", contrastRatio(p.calmCardMuted, p.calmCard)),
                    contrastRatio(p.calmCardMuted, p.calmCard) >= 4.5f)
                assertTrue(fail(name, "$variant calmCardAccent", contrastRatio(p.calmCardAccent, p.calmCard)),
                    contrastRatio(p.calmCardAccent, p.calmCard) >= 4.5f)
            }
        }
    }

    @Test
    fun `the boycott verdict is white on clear red in both themes`() {
        for ((name, light) in RafeeqThemes.all) {
            for ((variant, p) in listOf("light" to light, "dark" to light.forDark().withDarkWash())) {
                val ratio = contrastRatio(p.boycottText, p.boycottFill)
                assertTrue(fail(name, "$variant boycott label", ratio), ratio >= 4.5f)
            }
        }
    }

    @Test
    fun `the light card is white and the paper is not`() {
        // Reversed on muse's ruling (main, 22 Dec): the white card is the design, not the defect. The page is
        // porcelain (#F4F7F6) and the card on it is pure white, which is what lifts the card off the page - so the
        // pin that demanded a non-white card was holding a decision nobody made. What still has to hold is the pair:
        // the card is white, and it is a different tone from the paper it sits on, or the card has no edge.
        for ((name, light) in RafeeqThemes.all) {
            assertTrue("$name paints a card that is not white", light.cardSurface == Color(0xFFFFFFFF))
            assertTrue("$name paints a card the same tone as its paper", light.cardSurface != light.paper)
        }
    }
}
