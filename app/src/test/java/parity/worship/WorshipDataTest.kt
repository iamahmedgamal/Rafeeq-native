package parity.worship

import eg.rafeeq.app.worship.WorshipData
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pins the exported content tables to the legacy data: counts, the first and last row of each table, and the EveryAyah url builder. */
class WorshipDataTest {
    private val pin = JSONObject(javaClass.getResourceAsStream("/worship/data.json")!!.bufferedReader().readText())

    @Test
    fun countsMatchLegacy() {
        assertEquals(pin.getInt("surahCount"), WorshipData.SURAHS.size)
        assertEquals(pin.getInt("adhkarCount"), WorshipData.ADHKAR.size)
        assertEquals(pin.getInt("catCount"), WorshipData.ADHKAR_CATS.size)
        assertEquals(pin.getInt("reciterCount"), WorshipData.RECITERS.size)
    }

    @Test
    fun firstAndLastRowsMatchLegacy() {
        val first = pin.getJSONArray("firstSurah")
        val firstSurah = WorshipData.SURAHS.first()
        assertEquals(first.getInt(0), firstSurah.number)
        assertEquals(first.getString(1), firstSurah.name)
        assertEquals(first.getInt(2), firstSurah.ayahs)
        assertEquals(first.getString(3), firstSurah.place)

        val last = pin.getJSONArray("lastSurah")
        val lastSurah = WorshipData.SURAHS.last()
        assertEquals(last.getInt(0), lastSurah.number)
        assertEquals(last.getString(1), lastSurah.name)

        val firstDhikr = pin.getJSONObject("firstDhikr")
        val dhikr = WorshipData.ADHKAR.first()
        assertEquals(firstDhikr.getString("id"), dhikr.id)
        assertEquals(firstDhikr.getString("cat"), dhikr.cat)
        assertEquals(firstDhikr.getInt("count"), dhikr.count)
        assertEquals(firstDhikr.getString("ref"), dhikr.ref)
        assertEquals(firstDhikr.getString("text"), dhikr.text)

        val lastDhikr = pin.getJSONObject("lastDhikr")
        assertEquals(lastDhikr.getString("id"), WorshipData.ADHKAR.last().id)
        assertEquals(lastDhikr.getString("text"), WorshipData.ADHKAR.last().text)
    }

    @Test
    fun everyAyahUrlsMatchLegacy() {
        val spec = pin.getJSONObject("everyAyah")
        val urls = WorshipData.buildEveryAyahUrls(spec.getString("reciter"), spec.getInt("surah"), spec.getInt("ayah"))
        val expected = spec.getJSONArray("urls")
        assertEquals(expected.length(), urls.size)
        for (i in urls.indices) assertEquals(expected.getString(i), urls[i])
        // Regenerated from the legacy function itself: an unknown reciter falls back to الحصري rather than
        // returning nothing, and the file name carries its .mp3. The old pin had neither.
        val unknown = spec.getJSONArray("unknownReciterUrls")
        val got = WorshipData.buildEveryAyahUrls("nope", 1, 1)
        for (i in got.indices) assertEquals(unknown.getString(i), got[i])
    }
}
