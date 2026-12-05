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
 * Port of ensurePageMeta (Worship.jsx:236-259): one request per page, cached under the legacy key
 * so an imported store serves its pages offline exactly as before.
 */
object MushafPageFetch {
    const val EDITION = "quran-uthmani"
    fun cacheKey(page: Int) = "rafeeq_mushaf_p_v2_$page"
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
        if (arr.isEmpty()) return null
        val ayahs = arr.mapNotNull { item ->
            val a = Json.asObject(item) ?: return@mapNotNull null
            val n = num(a["n"])
            if (n < 1) return@mapNotNull null
            PageAyah(n, num(a["sura"]), Json.string(a["surah"]) ?: "", num(a["globalNum"]), Json.string(a["t"]) ?: "")
        }
        if (ayahs.isEmpty() || ayahs.first().sura == 0) return null
        val juz = num(obj["juz"]).takeIf { it in 1..30 } ?: MushafIndex.juzForPage(page)
        return MushafPage(
            page = page,
            juz = juz,
            surahNum = num(obj["surahNum"]).takeIf { it in 1..114 } ?: ayahs.first().sura,
            surahName = (Json.string(obj["surahName"]) ?: "").ifBlank { ayahs.first().surah },
            ayahs = ayahs
        )
    }

    /** The API body: code 200 and a non-empty ayah list, otherwise nothing. */
    fun parse(body: JSONObject?, page: Int): MushafPage? {
        if (body == null || body.optInt("code", 0) != 200) return null
        val data = body.optJSONObject("data") ?: return null
        val arr = data.optJSONArray("ayahs") ?: return null
        if (arr.length() == 0) return null
        val first = arr.optJSONObject(0) ?: return null
        val firstSurah = first.optJSONObject("surah")
        val surahNum = firstSurah?.optInt("number", 0)?.takeIf { it in 1..114 } ?: MushafIndex.surahForPage(page)
        val surahName = firstSurah?.optString("name").orEmpty()
        val ayahs = (0 until arr.length()).mapNotNull { i ->
            val a = arr.optJSONObject(i) ?: return@mapNotNull null
            PageAyah(
                n = a.optInt("numberInSurah", 0),
                sura = a.optJSONObject("surah")?.optInt("number", 0)?.takeIf { it in 1..114 } ?: surahNum,
                surah = a.optJSONObject("surah")?.optString("name").orEmpty().ifBlank { surahName },
                globalNum = a.optInt("number", 0),
                text = a.optString("text")
            )
        }.filter { it.n >= 1 && it.text.isNotBlank() }
        if (ayahs.isEmpty()) return null
        val juz = first.optInt("juz", 0).takeIf { it in 1..30 } ?: MushafIndex.juzForPage(page)
        return MushafPage(page, juz, surahNum, surahName, ayahs)
    }

    /** Cached first, network second; a failed fetch leaves the cache untouched. */
    suspend fun ensure(store: WorshipStore?, page: Int, http: suspend (String) -> JSONObject?): MushafPage? {
        readCache(store, page)?.let { return it }
        val parsed = parse(http(url(page)), page) ?: return null
        writeCache(store, page, parsed)
        return parsed
    }
}
