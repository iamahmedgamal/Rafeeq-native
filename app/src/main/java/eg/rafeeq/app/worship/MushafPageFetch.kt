package eg.rafeeq.app.worship

import eg.rafeeq.app.expenses.Json
import org.json.JSONObject

/** One ayah on a page, exactly the four fields legacy keeps (Worship.jsx:250-256). */
data class PageAyah(val n: Int, val sura: Int, val surah: String, val globalNum: Int, val text: String)

/** A whole page of text: what the reader shows when the page image is not on the device. */
data class MushafPage(
    val page: Int,
    val juz: Int,
    val surahNum: Int,
    val surahName: String,
    val ayahs: List<PageAyah>
)

/**
 * Port of ensurePageMeta (Worship.jsx:236-259): one request per page, cached under a new identity-validated key.
 */
object MushafPageFetch {
    const val EDITION = "quran-uthmani"
    fun cacheKey(page: Int) = "rafeeq_mushaf_p_v3_$page"
    fun url(page: Int) = "https://api.alquran.cloud/v1/page/$page/$EDITION"

    fun readCache(store: WorshipStore?, page: Int): MushafPage? {
        val raw = store?.get(cacheKey(page)) ?: return null
        val obj = try { Json.asObject(Json.parse(raw)) } catch (e: Exception) { null } ?: return null
        return parseStored(obj, page)
    }

    private fun num(v: Any?): Int = Math.round(Json.number(v) ?: Double.NaN).toInt()

    fun writeCache(store: WorshipStore?, page: Int, page1: MushafPage) {
        val payload = linkedMapOf<String, Any?>(
            "page" to page1.page,
            "juz" to page1.juz,
            "surahNum" to page1.surahNum,
            "surahName" to page1.surahName,
            "ayahs" to page1.ayahs.map { a ->
                linkedMapOf<String, Any?>("n" to a.n, "sura" to a.sura, "surah" to a.surah, "globalNum" to a.globalNum, "t" to a.text)
            }
        )
        try { store?.set(cacheKey(page), Json.write(payload)) } catch (e: Exception) {
        }
    }

    /** The cached shape, with the same guards legacy applies before trusting it. */
    private fun parseStored(obj: Map<String, Any?>, page: Int): MushafPage? {
        val arr = Json.asArray(obj["ayahs"]) ?: return null
        if (arr.isEmpty() || num(obj["page"]) != page) return null
        val ayahs = arr.map { item ->
            val a = Json.asObject(item) ?: return null
            val n = num(a["n"])
            if (n < 1) return null
            PageAyah(n, num(a["sura"]), Json.string(a["surah"]) ?: "", num(a["globalNum"]), Json.string(a["t"]) ?: "")
        }
        if (!validAyahs(ayahs)) return null
        val juz = num(obj["juz"]).takeIf { it in 1..30 } ?: MushafIndex.juzForPage(page)
        return MushafPage(
            page = page,
            juz = juz,
            surahNum = num(obj["surahNum"]).takeIf { it in 1..114 } ?: ayahs.first().sura,
            surahName = (Json.string(obj["surahName"]) ?: "").ifBlank { ayahs.first().surah },
            ayahs = ayahs
        )
    }

    private fun validAyahs(ayahs: List<PageAyah>): Boolean =
        ayahs.isNotEmpty() && ayahs.all { it.n > 0 && it.sura in 1..114 && it.globalNum > 0 && it.text.isNotBlank() } &&
            ayahs.distinctBy { it.sura to it.n }.size == ayahs.size &&
            ayahs.zipWithNext().all { (a, b) -> b.globalNum == a.globalNum + 1 }

    /** All rows must carry explicit verse identity: pages may cross surah boundaries. */
    fun parse(body: JSONObject?, page: Int): MushafPage? {
        if (body == null || body.optInt("code", 0) != 200) return null
        val data = body.optJSONObject("data") ?: return null
        if (data.has("number") && data.optInt("number") != page) return null
        val arr = data.optJSONArray("ayahs") ?: return null
        if (arr.length() == 0) return null
        val first = arr.optJSONObject(0) ?: return null
        val ayahs = (0 until arr.length()).map { i ->
            val a = arr.optJSONObject(i) ?: return null
            val surah = a.optJSONObject("surah") ?: return null
            PageAyah(a.optInt("numberInSurah"), surah.optInt("number"), surah.optString("name"),
                a.optInt("number"), a.optString("text"))
        }
        if (!validAyahs(ayahs)) return null
        val juz = first.optInt("juz", 0).takeIf { it in 1..30 } ?: MushafIndex.juzForPage(page)
        return MushafPage(page, juz, ayahs.first().sura, ayahs.first().surah, ayahs)
    }

    /** Cached first, network second; a failed fetch leaves the cache untouched. */
    suspend fun ensure(store: WorshipStore?, page: Int, http: suspend (String) -> JSONObject?): MushafPage? {
        readCache(store, page)?.let { return it }
        val parsed = parse(http(url(page)), page) ?: return null
        writeCache(store, page, parsed)
        return parsed
    }
}
