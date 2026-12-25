package eg.rafeeq.app.mushaf

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.util.zip.GZIPInputStream

/**
 * The bundled ayah metadata (main, 25 Dec).
 *
 * The pack is what makes the long press work offline and what keeps `meta?.ayahs ?: return` from ever being reached
 * on a real page. Both of those are only true if the shipped file really carries every page and every ayah, so this
 * test reads the ASSET ITSELF - not a fixture - and fails the build when a regeneration loses a page, drops an ayah,
 * blanks a text, or grows the file past what the APK was measured to carry.
 */
class MushafMetaPackTest {

    private val gz: File by lazy {
        val direct = File("app/src/main/assets/${MushafMetaPack.ASSET}")
        if (direct.isFile) direct else {
            var dir: File? = File("").absoluteFile
            while (dir != null) {
                val candidate = File(dir, "app/src/main/assets/${MushafMetaPack.ASSET}")
                if (candidate.isFile) return@lazy candidate
                dir = dir.parentFile
            }
            error("the bundled pack is missing: app/src/main/assets/${MushafMetaPack.ASSET}")
        }
    }

    private fun json(): String =
        GZIPInputStream(gz.inputStream()).bufferedReader(Charsets.UTF_8).use { it.readText() }

    private fun pack(): Map<Int, MushafAyahinfo.PageMeta> = MushafMetaPack.parse(json())

    /** The name's letters only: no diacritics, no Quranic annotation marks, alef wasla read as an alef. */
    private fun letters(name: String): String = buildString {
        for (ch in name) {
            when {
                ch in '\u064B'..'\u065F' -> Unit
                ch in '\u06D6'..'\u06ED' -> Unit
                ch == '\u0640' || ch == '\u0670' -> Unit
                ch == '\u0671' -> append('\u0627')
                ch in '\u0621'..'\u064A' -> append(ch)
                else -> Unit
            }
        }
    }

    @Test fun theBundledPackCarriesAll604PagesAndEveryAyah() {
        val pack = pack()
        assertEquals("the Mushaf is 604 pages", 604, pack.size)
        assertEquals("page numbers are 1..604", (1..604).toList(), pack.keys.sorted())
        val ayahs = pack.values.sumOf { it.ayahs.size }
        assertEquals("the Quran is 6,236 ayahs", 6236, ayahs)
        for ((page, meta) in pack) {
            assertEquals("the page's own number", page, meta.page)
            assertTrue("page $page has no ayahs - the reader would show it as unanswered", meta.ayahs.isNotEmpty())
            assertTrue("page $page carries no juz", meta.juz in 1..30)
            assertTrue("page $page's first surah is out of range", meta.firstSurah in 1..114)
            assertTrue("page $page's first surah has no name", meta.firstSurahNameAr.isNotBlank())
            for (a in meta.ayahs) {
                assertTrue("page $page: surah ${a.sura} out of range", a.sura in 1..114)
                assertTrue("page $page: ayah number ${a.numberInSurah}", a.numberInSurah >= 1)
                assertTrue("page $page: ayah ${a.sura}:${a.numberInSurah} has no text", a.text.isNotBlank())
                assertTrue(
                    "page $page: ayah ${a.sura}:${a.numberInSurah} has no surah name - the resume line would print a blank",
                    a.surahNameAr.isNotBlank(),
                )
                assertTrue("page $page: ayah ${a.sura}:${a.numberInSurah} has no global number", a.globalNumber in 1..6236)
            }
        }
    }

    @Test fun theFirstAndLastPagesReadAsThePrintedMushaf() {
        val pack = pack()
        val first = pack.getValue(1)
        assertEquals("page 1 is al-Fatiha", 1, first.firstSurah)
        assertEquals("page 1 carries the seven ayahs of al-Fatiha", 7, first.ayahs.size)
        // The API's own name carries its diacritics and the Quranic marks («سُورَةُ ٱلۡفَاتِحَةِ»), so the check is on
        // the letters, not on a spelling: strip everything that is not a letter and the alef wasla becomes an alef.
        assertTrue("page 1 names al-Fatiha: ${first.firstSurahNameAr}", letters(first.firstSurahNameAr).contains("فاتحة"))
        assertEquals("page 2 opens al-Baqara", 2, pack.getValue(2).firstSurah)
        val last = pack.getValue(604)
        assertEquals("page 604 opens al-Ikhlas", 112, last.firstSurah)
        assertEquals("the last page's juz", 30, last.juz)
        assertEquals("page 604 carries al-Ikhlas, al-Falaq and al-Nas", 15, last.ayahs.size)
        assertEquals("page 604 ends the Quran", 6236, last.ayahs.last().globalNumber)
    }

    @Test fun everyAyahCarriesTheNameOfItsOwnSurah() {
        val pack = pack()
        // Page 604 is three surahs, so a page-wide name would be wrong on two thirds of it.
        val names = pack.getValue(604).ayahs.map { it.surahNameAr }.distinct()
        assertEquals("page 604 carries three surah names", 3, names.size)
        assertEquals("page 604's surahs", listOf(112, 113, 114), pack.getValue(604).ayahs.map { it.sura }.distinct())
        // And no ayah anywhere borrows a name that belongs to another surah: across the whole pack each surah must
        // resolve to exactly one name, the same one the reader prints on the page that starts it.
        val namesBySurah = HashMap<Int, MutableSet<String>>()
        for (meta in pack.values) {
            for (a in meta.ayahs) namesBySurah.getOrPut(a.sura) { HashSet() }.add(a.surahNameAr)
        }
        assertEquals("every surah is named", 114, namesBySurah.size)
        for ((sura, names) in namesBySurah) {
            assertEquals("surah $sura carries more than one name: $names", 1, names.size)
        }
    }

    @Test fun aPageWithoutAyahsIsMissingNotEmpty() {
        // The reader's "no metadata" state must stay reachable: an empty page is left out of the map, never carried as
        // a page with zero ayahs, because a carried empty page is exactly what `meta?.ayahs ?: return` cannot see.
        val parsed = MushafMetaPack.parse(
            """{"v":1,"names":["سُورَةُ ٱلْفَاتِحَةِ"],"pages":[{"j":1,"fs":1,"a":[]},{"j":1,"fs":1,"a":[{"s":1,"n":1,"g":1,"t":"بِسْمِ"}]}]}"""
        )
        assertNull("an empty page is not carried", parsed[1])
        assertNotNull("the page after it still parses", parsed[2])
        assertEquals(1, parsed.getValue(2).ayahs.size)
        assertEquals("the surah name comes from the pack's own table", "سُورَةُ ٱلْفَاتِحَةِ", parsed.getValue(2).ayahs[0].surahNameAr)
    }

    @Test fun thePackIsReadableAgainFromScratch() {
        // A restart throws the process cache away and reads the asset again. Both reads must agree, byte for byte in
        // the fields the reader uses - a pack that only works from the cache is a pack that fails on the second launch.
        val first = pack()
        val second = MushafMetaPack.parse(json())
        assertEquals(first.size, second.size)
        for (page in listOf(1, 2, 293, 400, 604)) {
            val a = first.getValue(page)
            val b = second.getValue(page)
            assertEquals("page $page ayah count", a.ayahs.size, b.ayahs.size)
            assertEquals("page $page first surah", a.firstSurah, b.firstSurah)
            assertEquals("page $page juz", a.juz, b.juz)
            assertEquals("page $page first text", a.ayahs.first().text, b.ayahs.first().text)
            assertEquals("page $page last text", a.ayahs.last().text, b.ayahs.last().text)
        }
    }

    @Test fun thePackStaysSmallerThanOnePageImage() {
        // Measured 315,992 bytes when it shipped. The point of the bundle is that it costs less than a page image, so a
        // regeneration that doubles it (or drops the gzip) is a regression the build should catch, not a surprise in
        // the APK size.
        assertTrue("the gzipped pack is ${gz.length()} bytes", gz.length() < 400_000)
    }
}
