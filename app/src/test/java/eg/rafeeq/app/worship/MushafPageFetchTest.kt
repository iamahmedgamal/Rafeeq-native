package eg.rafeeq.app.worship

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** ensurePageMeta (Worship.jsx:236-259) against bodies shaped like the real api.alquran.cloud response. */
class MushafPageFetchTest {

    private class Mem : WorshipStore {
        val map = mutableMapOf<String, String>()
        override fun get(key: String) = map[key]
        override fun set(key: String, value: String) { map[key] = value }
        override fun remove(key: String) { map.remove(key) }
    }

    private fun body(page: Int, ayahs: String, code: Int = 200) = JSONObject(
        """{"code":$code,"status":"OK","data":{"number":$page,"ayahs":[$ayahs],"surahs":{}}}"""
    )

    private val twoAyahs =
        """{"number":1,"text":"بِسْمِ ٱللَّهِ","numberInSurah":1,"juz":1,"surah":{"number":1,"name":"سُورَةُ ٱلْفَاتِحَةِ"}},""" +
            """{"number":2,"text":"ٱلْحَمْدُ لِلَّهِ","numberInSurah":2,"juz":1,"surah":{"number":1,"name":"سُورَةُ ٱلْفَاتِحَةِ"}}"""

    @Test fun parsesTheApiShape() {
        val p = MushafPageFetch.parse(body(1, twoAyahs), 1)!!
        assertEquals(1, p.page)
        assertEquals(1, p.juz)
        assertEquals(1, p.surahNum)
        assertEquals("سُورَةُ ٱلْفَاتِحَةِ", p.surahName)
        assertEquals(2, p.ayahs.size)
        assertEquals(2, p.ayahs[1].n)
        assertEquals(2, p.ayahs[1].globalNum)
        assertEquals("ٱلْحَمْدُ لِلَّهِ", p.ayahs[1].text)
    }

    @Test fun rejectsNonOkAndEmpty() {
        assertNull(MushafPageFetch.parse(body(1, twoAyahs, code = 404), 1))
        assertNull(MushafPageFetch.parse(body(1, ""), 1))
        assertNull(MushafPageFetch.parse(null, 1))
        assertNull(MushafPageFetch.parse(JSONObject("""{"code":200,"data":{}}"""), 1))
    }

    /** A page whose ayahs carry no surah or juz falls back to the page tables, the way legacy does. */
    @Test fun fallsBackToThePageTable() {
        val bare = """{"number":50,"text":"x","numberInSurah":1}"""
        val p = MushafPageFetch.parse(body(50, bare), 50)!!
        assertEquals(3, p.surahNum)
        assertEquals(MushafIndex.juzForPage(50), p.juz)
        assertTrue(p.surahName.isEmpty())
    }

    /** When the body does carry a juz, the body wins - legacy reads first.juz, not the table. */
    @Test fun theBodyJuzWins() {
        val bare = """{"number":50,"text":"x","numberInSurah":1,"juz":3}"""
        assertEquals(3, MushafPageFetch.parse(body(50, bare), 50)!!.juz)
    }

    @Test fun cacheRoundTripsUnderTheLegacyKey() {
        val store = Mem()
        val p = MushafPageFetch.parse(body(1, twoAyahs), 1)!!
        MushafPageFetch.writeCache(store, 1, p)
        assertTrue(store.map.containsKey("rafeeq_mushaf_p_v2_1"))
        val back = MushafPageFetch.readCache(store, 1)!!
        assertEquals(p.ayahs.map { it.text }, back.ayahs.map { it.text })
        assertEquals(p.surahName, back.surahName)
        assertEquals(p.juz, back.juz)
    }

    @Test fun aBrokenCacheRowIsIgnored() {
        val store = Mem()
        store.set("rafeeq_mushaf_p_v2_7", """{"page":7,"ayahs":[]}""")
        assertNull(MushafPageFetch.readCache(store, 7))
        store.set("rafeeq_mushaf_p_v2_8", "not json")
        assertNull(MushafPageFetch.readCache(store, 8))
    }

    @Test fun ensurePrefersTheCacheAndWritesOnSuccess() = kotlinx.coroutines.runBlocking {
        val store = Mem()
        val p = MushafPageFetch.parse(body(1, twoAyahs), 1)!!
        MushafPageFetch.writeCache(store, 1, p)
        var called = false
        val hit = MushafPageFetch.ensure(store, 1) { called = true; null }
        assertEquals(2, hit!!.ayahs.size)
        assertTrue(!called)

        val miss = MushafPageFetch.ensure(store, 2) { JSONObject("""{"code":200,"data":{"ayahs":[$twoAyahs]}}""") }
        assertEquals(2, miss!!.ayahs.size)
        assertTrue(store.map.containsKey("rafeeq_mushaf_p_v2_2"))

        assertNull(MushafPageFetch.ensure(Mem(), 3) { null })
    }
}
