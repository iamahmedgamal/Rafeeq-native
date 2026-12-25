package eg.rafeeq.app.worship

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The tafsir merge (Worship.jsx:336-345): position pairing, surah fallbacks, and the cache. */
class TafsirFetchTest {

    private class Mem : WorshipStore {
        val map = mutableMapOf<String, String>()
        override fun get(key: String) = map[key]
        override fun set(key: String, value: String) { map[key] = value }
        override fun remove(key: String) { map.remove(key) }
    }

    private val meta = MushafPage(
        2, 1, 2, "البقرة",
        listOf(
            PageAyah(1, 2, "البقرة", 2, "الم"),
            PageAyah(2, 2, "البقرة", 3, "ذَٰلِكَ ٱلْكِتَٰبُ")
        )
    )

    private fun edition(json: String, code: Int = 200) = JSONObject("""{"code":$code,"data":{"ayahs":[$json]}}""")

    @Test fun pairsByIdentityAndCarriesTheVerse() {
        val body = edition(
            """{"numberInSurah":1,"text":"تفسير الأول","surah":{"number":2,"name":"البقرة"}},""" +
                """{"numberInSurah":2,"text":"تفسير الثاني"}"""
        )
        val items = TafsirFetch.merge(body, meta, 2)
        assertEquals(2, items.size)
        assertEquals("تفسير الأول", items[0].tafsir)
        assertEquals("الم", items[0].uthmani)
        // The second entry carries no surah, so it comes from the uniquely matching verse.
        assertEquals(2, items[1].sura)
        assertEquals("البقرة", items[1].surahName)
        assertEquals("ذَٰلِكَ ٱلْكِتَٰبُ", items[1].uthmani)
    }

    @Test fun reversedRowsMatchByIdentityAndBadRowsNeverShiftCommentary() {
        val a = """{"numberInSurah":1,"text":"one","surah":{"number":2}}"""
        val b = """{"numberInSurah":2,"text":"two","surah":{"number":2}}"""
        assertEquals(meta.ayahs[0].text, TafsirFetch.merge(edition("$b,$a"), meta, 2)[0].uthmani)
        assertTrue(TafsirFetch.merge(edition("$a,{},$b"), meta, 2).isEmpty())
        assertTrue(TafsirFetch.merge(edition("$a,$a"), meta, 2).isEmpty())
        assertTrue(TafsirFetch.merge(edition("""{"numberInSurah":1,"text":"unknown"}"""), null, 2).isEmpty())
    }

    @Test fun aNonOkOrEmptyBodyIsNoTafsir() {
        assertEquals(0, TafsirFetch.merge(edition("""{"numberInSurah":1,"text":"x"}""", code = 500), meta, 2).size)
        assertEquals(0, TafsirFetch.merge(null, meta, 2).size)
        assertEquals(0, TafsirFetch.merge(edition(""), meta, 2).size)
    }

    @Test fun theCacheRoundTripsUnderTheValidatedKey() {
        val store = Mem()
        val items = listOf(TafsirItem(1, 2, "البقرة", "الم", "تفسير"))
        TafsirFetch.writeCache(store, "ar.muyassar", 2, items)
        assertTrue(store.map.containsKey("rafeeq_tafsir_v2_ar.muyassar_p_2"))
        val back = TafsirFetch.readCache(store, "ar.muyassar", 2)
        assertEquals(1, back.size)
        assertEquals("تفسير", back[0].tafsir)
        assertEquals("الم", back[0].uthmani)
    }

    @Test fun aBrokenCacheRowIsEmpty() {
        val store = Mem()
        store.set("rafeeq_tafsir_v2_ar.muyassar_p_9", "nonsense")
        assertEquals(0, TafsirFetch.readCache(store, "ar.muyassar", 9).size)
        store.set("rafeeq_tafsir_v2_ar.muyassar_p_10", """[{"n":0,"tafsir":"x"}]""")
        assertEquals(0, TafsirFetch.readCache(store, "ar.muyassar", 10).size)
    }

    @Test fun wrongEditionAndIncompleteRowsAreRejected() {
        val response = JSONObject("""{"code":200,"data":{"number":2,"edition":{"identifier":"ar.jalalayn"},"ayahs":[{"numberInSurah":1,"text":"one","surah":{"number":2}},{"numberInSurah":2,"text":"two","surah":{"number":2}}]}}""")
        assertTrue(TafsirFetch.merge(response, meta, 2, "ar.muyassar").isEmpty())
        assertEquals(2, TafsirFetch.merge(response, meta, 2, "ar.jalalayn").size)
        assertTrue(TafsirFetch.merge(response, meta.copy(page = 3), 3, "ar.jalalayn").isEmpty())
        assertTrue(TafsirFetch.validate(listOf(TafsirItem(1, 2, "", "", "one")), meta, 2).isEmpty())
    }

    @Test fun loadPrefersTheCacheAndWritesOnSuccess() = kotlinx.coroutines.runBlocking {
        val store = Mem()
        TafsirFetch.writeCache(store, "ar.muyassar", 2, listOf(TafsirItem(1, 2, "البقرة", "الم", "من الكاش"), TafsirItem(2, 2, "البقرة", "ذَٰلِكَ ٱلْكِتَٰبُ", "second")))
        var called = false
        val hit = TafsirFetch.load(store, 2, "ar.muyassar", meta) { called = true; null }
        assertEquals("من الكاش", hit[0].tafsir)
        assertTrue(!called)

        val wrong = TafsirFetch.load(store, 3, "ar.jalalayn", meta) { error("must not fetch wrong metadata") }
        assertTrue(wrong.isEmpty())
        val miss = TafsirFetch.load(store, 3, "ar.jalalayn", meta.copy(page = 3)) {
            JSONObject("""{"code":200,"data":{"number":3,"edition":{"identifier":"ar.jalalayn"},"ayahs":[{"numberInSurah":1,"text":"جلالين","surah":{"number":2}},{"numberInSurah":2,"text":"second","surah":{"number":2}}]}}""")
        }
        assertEquals("جلالين", miss[0].tafsir)
        assertTrue(store.map.containsKey("rafeeq_tafsir_v2_ar.jalalayn_p_3"))
    }
}
