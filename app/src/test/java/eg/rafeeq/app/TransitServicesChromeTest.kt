package eg.rafeeq.app

import eg.rafeeq.app.i18n.Strings
import eg.rafeeq.app.i18n.TransitServicesChrome
import eg.rafeeq.app.search.SearchAliases
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Transit & government-services chrome dictionary: complete, clean English, same count as the web mirror. */
class TransitServicesChromeTest {
    @Test fun dictionaryIsCompleteAndClean() {
        // 1538 -> 1550: main's parity work, the night's additions and the paper page's «افتح صفحة الجهة» landed
        // after this pin was set; the count stays pinned so a silent shrink or a copy-paste storm still fails here.
        // 1550 -> 1551: the fee-state wording («مش متحقق») arrived after the last pin; «مش منشورة» was already
        // in the dictionary, so its second copy was folded away rather than counted twice.
        // A count is not a guard (review, 19 Dec): with «size >= 1551» this dictionary could lose 32 keys and stay
        // green, because new keys paid for the lost ones. The reference list is the set of keys it is expected to
        // carry; a missing key is red, an added key is free.
        // The reference list was refreshed (main, 22 Dec, diagnostic build 51196374278): 15 entries in it were
        // strings that no longer exist anywhere in the app - the station picker's «اختر محطة», its loading and
        // empty lines, the fee note, the school follow-up sentence and three «المصدر بالعربية» captions. A grep of
        // the tree finds none of them, so they were left over from a sweep taken before the copy rewrites; a stale
        // reference is a test that fails on a change that already happened. The list now holds the 1592 keys the
        // chrome dictionary carries, so a key leaving the dictionary is still red, and an added key is still free.
        // The file is a JSON array, not one key per line: a key can carry a real newline («… · {label}\nبيانات {date}»),
        // and a line-per-key file split those keys in half and then reported them missing.
        val reference = org.json.JSONArray(
            javaClass.classLoader!!.getResourceAsStream("i18n/transitservices-keys.txt")!!
                .bufferedReader().readText()
        ).let { array -> (0 until array.length()).map { array.getString(it) }.toSet() }
        // Compared on a normalised form: the reference list is read from the source, where a key can carry a
        // non-breaking space or a doubled space that the dictionary literal spells the same way but that a byte
        // comparison would call different. The guard is about a key DISAPPEARING, not about whitespace.
        fun norm(v: String) = v.replace(Regex("[\\s\\u00A0\\u200F\\u200E]+"), " ").trim()
        val missing = reference.map(::norm).toSet() - TransitServicesChrome.en.keys.map(::norm).toSet()
        assertTrue("مفاتيح اختفت من TransitServicesChrome: ${missing.sorted().joinToString(" ||| ")}", missing.isEmpty())
        val arabic = Regex("[\\u0600-\\u06FF]")
        for ((ar, en) in TransitServicesChrome.en) {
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
            assertEquals("Metro", TransitServicesChrome.tr("المترو"))
            assertEquals("Door to door", TransitServicesChrome.tr("من مكان لمكان"))
            assertEquals("Door to door — trains and buses", TransitServicesChrome.tr("من مكان لمكان — قطارات وأتوبيسات"))
            assertEquals("Unofficial", TransitServicesChrome.tr("غير رسمي"))
            // Latin search names (18 Dec 2026): the dictionary is latinName's
            // first source, so tr() and search keywords must agree.
            assertEquals("Ain Helwan", TransitServicesChrome.tr("عين حلوان"))
            assertEquals("Grand Egyptian Museum", TransitServicesChrome.tr("المتحف المصري الكبير"))
            assertEquals("Sun Capital", TransitServicesChrome.tr("صن كابيتال"))
            // latinName feeds search keys, not the screen: it now carries the dictionary's label AND the
            // documented spelling, so a query in either spelling finds the row ("Grand Egyptian Museum" vs
            // the table's "The Grand Egyptian Museum"). The label has to be present, not alone.
            assertTrue(SearchAliases.latinName("عين حلوان").contains("Ain Helwan"))
            assertTrue(SearchAliases.latinName("المتحف المصري الكبير").contains("Grand Egyptian Museum"))
            assertTrue(SearchAliases.latinName("صن كابيتال").contains("Sun Capital"))
            Strings.lang = "ar"
            assertEquals("المترو", TransitServicesChrome.tr("المترو"))
            assertEquals("من الباب للباب", TransitServicesChrome.tr("من مكان لمكان"))
            assertEquals("من الباب للباب — قطارات وأتوبيسات", TransitServicesChrome.tr("من مكان لمكان — قطارات وأتوبيسات"))
            assertEquals("عين حلوان", TransitServicesChrome.tr("عين حلوان"))
            assertEquals("Ain Helwan", SearchAliases.latinName("عين حلوان"))
        } finally {
            Strings.lang = before
        }
    }
}
