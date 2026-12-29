package eg.rafeeq.app.cards

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Main's ruling (29 Dec 2026): one bad row is not a bad bank. The parser used to return null for the
 * whole document when a single row carried an unknown kind or palette, so the 369-row bank being
 * prepared would have arrived as nothing and the app would have quietly kept the bundled deck.
 *
 * The case main specified: a document with one `hadith` row, one row with a wrong palette, and 367
 * good rows must come out with 368 usable rows and the two bad rows skipped.
 */
class PublishedCardsRowSkipTest {

    private fun row(
        id: String,
        kind: String = "hadith",
        palette: String = "nile",
        published: Boolean = true,
        body: String = "نص البطاقة",
    ): JSONObject = JSONObject(
        mapOf(
            "id" to id,
            "title" to "عنوان",
            "body" to body,
            "source" to "https://sunnah.com/bukhari:1",
            "palette" to palette,
            "kind" to kind,
            "published" to published,
        ),
    )

    private fun doc(rows: List<JSONObject>): JSONObject =
        JSONObject(mapOf("schemaVersion" to 1, "templates" to rows))

    @Test
    fun hadithIsAKnownKind() {
        val parsed = PublishedDailyCards.parse(doc(listOf(row("h1"))))
        assertNotNull("a hadith row must not reject the document", parsed)
        assertEquals(1, parsed!!.cards.size)
        assertEquals("hadith", parsed.cards[0].kind)
    }

    @Test
    fun oneBadRowIsSkippedAndTheRestArrives() {
        val rows = mutableListOf<JSONObject>()
        rows.add(row("bad-kind", kind = "not-a-kind"))
        rows.add(row("bad-palette", palette = "pink"))
        repeat(367) { rows.add(row("ok-$it")) }
        val parsed = PublishedDailyCards.parse(doc(rows))
        assertNotNull("two bad rows must not throw away 367 good ones", parsed)
        assertEquals(367, parsed!!.cards.size)
        assertTrue(parsed.cards.none { it.id == "bad-kind" || it.id == "bad-palette" })
    }

    @Test
    fun structuralDamageStillRejectsTheDocument() {
        assertNull(
            "no schemaVersion is a bad bank, not a bad row",
            PublishedDailyCards.parse(JSONObject(mapOf("templates" to listOf(row("a"))))),
        )
        assertNull(
            "no templates at all is a bad bank",
            PublishedDailyCards.parse(JSONObject(mapOf("schemaVersion" to 1))),
        )
    }

    @Test
    fun aFullBankBecomesTheSourceAndAShortOneDoesNot() {
        val full = PublishedDailyCards.parse(doc(List(365) { row("full-$it") }))!!
        assertTrue("365 valid rows is a full bank", full.isFullBank)
        val short = PublishedDailyCards.parse(doc(List(364) { row("short-$it") }))!!
        assertTrue("364 is not", !short.isFullBank)
    }

    @Test
    fun aFullBankAnswersEveryDayFromItsOwnRows() {
        val bank = List(365) { row("bank-$it") }.let { rows ->
            PublishedDailyCards.parse(doc(rows))!!.cards
        }
        val ids = bank.map { it.id }.toSet()
        val days = listOf("2026-12-29", "2026-12-30", "2027-01-15", "2027-06-01", "2027-12-20")
        for (day in days) {
            val card = DailyCardDeck.cardForDay(day, personal = emptyList(), deck = bank)
            assertNotNull("day $day has a card", card)
            assertTrue(
                "day $day must come from the published bank, not the bundled deck",
                card!!.id in ids,
            )
        }
    }
}
