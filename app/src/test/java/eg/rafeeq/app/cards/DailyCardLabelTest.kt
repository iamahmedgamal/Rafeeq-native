package eg.rafeeq.app.cards

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Ahmed, 2026-12-14: no «حاجة واحدة» over the card, and the classification
 * follows the card's real kind — a dua is never labelled advice.
 */
class DailyCardLabelTest {

    private fun card(kind: String, source: String, title: String = "عنوان") =
        DailyCard(id = "x", title = title, body = "نص", kind = kind, palette = "nile", source = source)

    @Test fun duaIsLabelledDuaWithItsSource() {
        val dua = card(
            "dua",
            "سنن ابن ماجه 3846 — صحيح (دار السلام) — https://sunnah.com/ibnmajah:3846",
            title = "دعاء الرضا",
        )
        assertEquals("دعاء من السنة", DailyCardLabel.kindLabel(dua))
        // Book + number + grade only: the grader parenthesis wrapped and left
        // «(السلام)» alone on its own line in Ahmed's video; full citation stays in source.
        assertEquals("سنن ابن ماجه 3846 — صحيح", DailyCardLabel.attribution(dua))
    }

    @Test fun ayahIsLabelledAyahWithSurahAndAyah() {
        val ayah = card("devotional", "https://quran.com/2/152")
        assertEquals("آية من القرآن", DailyCardLabel.kindLabel(ayah))
        assertEquals("القرآن الكريم · 2:152", DailyCardLabel.attribution(ayah))
    }

    @Test fun onlyAdviceCarriesTheNotHadithGuard() {
        val advice = card("advice", "https://rafeeq-eg.pages.dev/?card=advice-x")
        assertEquals("نصيحة من رفيق", DailyCardLabel.kindLabel(advice))
        assertEquals("نصيحة من رفيق، مش حديث ولا آية", DailyCardLabel.attribution(advice))
    }

    @Test fun unknownKindNeverClaimsDuaOrAyah() {
        val unknown = card("something-else", "")
        assertEquals("نصيحة من رفيق", DailyCardLabel.kindLabel(unknown))
        assertTrue(DailyCardLabel.attribution(unknown).contains("مش حديث ولا آية"))
    }

    @Test fun everyDeckCardLabelsByItsKind() {
        for (card in DailyCardDeck.DECK) {
            val label = DailyCardLabel.kindLabel(card)
            val attribution = DailyCardLabel.attribution(card)
            assertFalse("${card.id} still says حاجة واحدة", label.contains("حاجة واحدة"))
            when (card.kind) {
                "dua" -> {
                    assertEquals(card.id, "دعاء من السنة", label)
                    assertFalse(card.id, attribution.contains("نصيحة"))
                    assertFalse(card.id, attribution.contains("http"))
                    assertTrue(card.id, attribution.isNotBlank())
                }
                "devotional" -> {
                    assertEquals(card.id, "آية من القرآن", label)
                    assertTrue(card.id, attribution.startsWith("القرآن الكريم"))
                }
                "advice" -> {
                    assertEquals(card.id, "نصيحة من رفيق", label)
                    assertEquals(card.id, "نصيحة من رفيق، مش حديث ولا آية", attribution)
                }
                else -> throw AssertionError("${card.id} has unknown kind ${card.kind}")
            }
        }
    }

    @Test fun shareImageFormatsAndFileNames() {
        val dua = DailyCardDeck.DECK.first { it.id == "dua-raditu-billah" }
        assertEquals(1080, DailyCardShareImage.Format.STORY.width)
        assertEquals(1920, DailyCardShareImage.Format.STORY.height)
        assertEquals(1080, DailyCardShareImage.Format.SQUARE.width)
        assertEquals(1080, DailyCardShareImage.Format.SQUARE.height)
        assertEquals(
            "rafeeq-card-dua-raditu-billah-story.png",
            DailyCardShareImage.fileName(dua, DailyCardShareImage.Format.STORY),
        )
        assertEquals(
            "rafeeq-card-dua-raditu-billah-square.png",
            DailyCardShareImage.fileName(dua, DailyCardShareImage.Format.SQUARE),
        )
    }
}
