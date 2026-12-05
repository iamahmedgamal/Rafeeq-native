package eg.rafeeq.app.worship

import eg.rafeeq.app.expenses.Json
import org.json.JSONObject

/** One ayah's tafsir, with the uthmani text beside it (Worship.jsx:338-343). */
data class TafsirItem(val n: Int, val sura: Int, val surahName: String, val uthmani: String, val tafsir: String)

/**
 * Port of the tafsir loader (Worship.jsx:321-357): one request per page per edition, cached under the
 * legacy key, and merged with the page text so each entry carries the verse as well as its commentary.
 */
object TafsirFetch {
    fun cacheKey(edition: String, page: Int) = "rafeeq_tafsir_${edition}_p_$page"
    fun url(page: Int, edition: String) = "https://api.alquran.cloud/v1/page/$page/$edition"

    fun readCache(store: WorshipStore?, edition: String, page: Int): List<TafsirItem> {
        val raw = store?.get(cacheKey(edition, page)) ?: return emptyList()
        val arr = try { Json.asArray(Json.parse(raw)) } catch (e: Exception) { null } ?: return emptyList()
        return arr.mapNotNull { item ->
            val o = Json.asObject(item) ?: return@mapNotNull null
            val n = Math.round(Json.number(o["n"]) ?: Double.NaN).toInt()
            val tafsir = Json.string(o["tafsir"]).orEmpty()
            if (n < 1 || tafsir.isBlank()) return@mapNotNull null
            TafsirItem(n, Math.round(Json.number(o["sura"]) ?: Double.NaN).toInt(), Json.string(o["surahName"]).orEmpty(), Json.string(o["uthmani"]).orEmpty(), tafsir)
        }
    }

    fun writeCache(store: WorshipStore?, edition: String, page: Int, items: List<TafsirItem>) {
        val payload = items.map { linkedMapOf<String, Any?>("n" to it.n, "sura" to it.sura, "surahName" to it.surahName, "uthmani" to it.uthmani, "tafsir" to it.tafsir) }
        try { store?.set(cacheKey(edition, page), Json.write(payload)) } catch (e: Exception) {
        }
    }

    /**
     * Merge the edition's ayahs with the page text. Legacy pairs them by position and falls back to the
     * page's own surah when an entry carries none, which matters because the edition response repeats the
     * surah only on the first ayah of a surah.
     */
    fun merge(edition: JSONObject?, meta: MushafPage?, page: Int): List<TafsirItem> {
        if (edition == null || edition.optInt("code", 0) != 200) return emptyList()
        val data = edition.optJSONObject("data") ?: return emptyList()
        val arr = data.optJSONArray("ayahs") ?: return emptyList()
        val out = ArrayList<TafsirItem>(arr.length())
        for (i in 0 until arr.length()) {
            val ta = arr.optJSONObject(i) ?: continue
            val n = ta.optInt("numberInSurah", 0)
            if (n < 1) continue
            val text = ta.optString("text")
            if (text.isBlank()) continue
            val surah = ta.optJSONObject("surah")
            val sura = surah?.optInt("number", 0)?.takeIf { it in 1..114 }
                ?: meta?.ayahs?.getOrNull(i)?.sura
                ?: MushafIndex.surahForPage(page)
            val name = surah?.optString("name").orEmpty().ifBlank {
                meta?.ayahs?.getOrNull(i)?.surah ?: meta?.surahName.orEmpty()
            }
            out += TafsirItem(n, sura, name, meta?.ayahs?.getOrNull(i)?.text.orEmpty(), text)
        }
        return out
    }

    /** Cached first; otherwise fetch and cache. A failed fetch leaves the cache alone and returns empty. */
    suspend fun load(store: WorshipStore?, page: Int, edition: String, meta: MushafPage?, http: suspend (String) -> JSONObject?): List<TafsirItem> {
        readCache(store, edition, page).let { if (it.isNotEmpty()) return it }
        val merged = merge(http(url(page, edition)), meta, page)
        if (merged.isNotEmpty()) writeCache(store, edition, page, merged)
        return merged
    }
}
