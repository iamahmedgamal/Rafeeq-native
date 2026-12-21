package eg.rafeeq.app.trains

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Muse's nine answers on the trains screen (21 December), pinned where they can be read: in the screen's own
 * source. A Compose screen cannot be asserted line by line without a render, and the render is the human check —
 * this is the pattern check that the copy, the single explanation, the button order and the class vocabulary are
 * the agreed ones and cannot quietly go back.
 *
 * What it does NOT do: it does not prove the card looks right.
 */
class TrainsScreenCopyTest {

    private fun source(): String {
        val roots = listOf("src/main/java", "app/src/main/java")
        val root = roots.map { File(it) }.firstOrNull { it.isDirectory }
            ?: error("no main source root found from ${File("").absolutePath}")
        return File(root, "eg/rafeeq/trains/TrainsScreens.kt").readText()
    }

    private fun count(haystack: String, needle: String): Int =
        Regex(Regex.escape(needle)).findAll(haystack).count()

    @Test fun theTimetableSectionHasOneTitleAndOneExplanation() {
        val text = source()
        // 1: the heading is the sentence Muse wrote, and the counted variant is gone from the screen.
        assertEquals(1, count(text, "\"قطارات في الجدول، ومفيش رد حجز ليها دلوقتي.\""))
        assertEquals(0, count(text, "في جدول اليوم بس — {count} قطار مش معروضين للبيع"))
        // 2: the badge on the card is the short form of the same statement.
        assertEquals(1, count(text, "\"في الجدول بس\""))
        assertEquals(0, count(text, "مش معروض للبيع دلوقتي"))
        // 3: the reason is stated once, on the heading, and never again on a card.
        assertEquals(1, count(text, "مواعيدها من جدول السكة الحديد الرسمي"))
        assertEquals(0, count(text, "التوافر من رد الحجز بس"))
    }

    @Test fun seatsComeBeforeStationsAndTrackingAndCrowdingAreGone() {
        val text = source()
        val seats = text.indexOf("\"اتأكد من المقاعد دلوقتي\"")
        val stations = text.indexOf("\"محطات القطار ومواعيدها\"")
        assertTrue("seats button missing", seats > 0)
        assertTrue("stations button missing", stations > 0)
        assertTrue("stations button must come after the seats button", seats < stations)
        assertEquals(0, count(text, "تتبّع رحلتي"))
        assertEquals(0, count(text, "بلّغ عن الزحام"))
        assertEquals(0, count(text, "الزحام (تقرير ركاب مؤكد)"))
    }

    @Test fun theFilterSitsWithTheFiltersAndSaysWhatItDoesToBothSections() {
        val text = source()
        // One control holds every filter (answer 5): the sheet, opened by the «فلترة» button. The inline chip row
        // that used to sit on the screen is gone with it, so the filters are in one place and one place only.
        assertTrue("every filter must live in one sheet", text.contains("fun TrainFilterSheet("))
        assertEquals("the separate class row must be gone", 0, count(text, "fun ClassChips("))
        // The button says how many filters are on, so a filter can never hide trains without saying so.
        assertTrue("the filter button must carry the active count", text.contains("activeFilterCount"))
        // The line under the filters says the truth about what they can reach: the class filter and «المتاح بس»
        // hide the timetable-only trains, because their class and their seats cannot be verified from a reply.
        assertTrue(
            "the line must say what each filter can reach",
            text.contains("قطارات الجدول مخفية لأن الدرجة أو التوافر مش مؤكدين"),
        )
        assertEquals("the false claim must be gone", 0, count(text, "الفلتر بيسري على القسمين"))
        // 9: whatever a filter hid is still counted, in words, for both sections.
        assertTrue(text.contains("قطارات مخفية بالفلتر"))
    }

    @Test fun theClassesAreNamedWithTheCardsOwnVocabulary() {
        val text = source()
        assertEquals("the short class map must be gone", 0, count(text, "shortClassAr"))
        assertTrue(
            "the chips must take the card's own class name",
            text.contains("RfChip(text = TransitServicesChrome.tr(EnrStations.classAr(code))"),
        )
        for (short in listOf("\"بريميوم\"", "\"تكييف أولى\"", "\"تكييف تانية\"", "\"تكييف تالتة\"", "\"عادية تانية\"")) {
            assertEquals("short label $short is still in the screen", 0, count(text, short))
        }
    }

    @Test fun theDayRidesTheCounterAndTheCounterStays() {
        val text = source()
        assertTrue(
            "«النهارده» must share the counter's line",
            text.contains("DateFormat.travelDay(date, LocalDate.now(CAIRO_ZONE)) + \" · \""),
        )
        // 8: the counter itself is still there, in words, for both sections.
        assertTrue(text.contains("\"قطار واحد للبيع\""))
        assertTrue(text.contains("\"قطار واحد في الجدول بس\""))
    }
}
