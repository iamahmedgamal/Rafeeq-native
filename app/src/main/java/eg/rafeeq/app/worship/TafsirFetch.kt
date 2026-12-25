package eg.rafeeq.app.worship

import eg.rafeeq.app.expenses.Json
import org.json.JSONObject

/** One ayah's tafsir, with the uthmani text beside it (Worship.jsx:338-343). */
data class TafsirItem(val n: Int, val sura: Int, val surahName: String, val uthmani: String, val tafsir: String)

/**
 * Port of the tafsir loader (Worship.jsx:321-357): one request per page per edition, cached under a versioned
 * identity-validated key, and merged with the page text so each entry carries the verse as well as its commentary.
 */
object TafsirFetch {
    fun cacheKey(edition: String, page: Int) = "rafeeq_tafsir_v2_${edition}_p_$page"
    fun url(page: Int, edition: String) = "https://api.alquran.cloud/v1/page/$page/$edition"

    fun readCache(store: WorshipStore?, edition: String, page: Int): List<TafsirItem> {
        val raw = store?.get(cacheKey(edition, page)) ?: return emptyList()
        val arr = try { Json.asArray(Json.parse(raw)) } catch (e: Exception) { null } ?: return emptyList()
        val items = arr.map { item ->
            val o = Json.asObject(item) ?: return emptyList()
            val n = Math.round(Json.number(o["n"]) ?: Double.NaN).toInt()
            val sura = Math.round(Json.number(o["sura"]) ?: Double.NaN).toInt()
            val tafsir = Json.string(o["tafsir"]).orEmpty()
            if (n < 1 || sura !in 1..114 || tafsir.isBlank()) return emptyList()
            TafsirItem(n, sura, Json.string(o["surahName"]).orEmpty(), Json.string(o["uthmani"]).orEmpty(), tafsir)
        }
        return items.takeIf { rows -> rows.distinctBy { it.sura to it.n }.size == rows.size }.orEmpty()
    }

    fun writeCache(store: WorshipStore?, edition: String, page: Int, items: List<TafsirItem>) {
        val payload = items.map { linkedMapOf<String, Any?>("n" to it.n, "sura" to it.sura, "surahName" to it.surahName, "uthmani" to it.uthmani, "tafsir" to it.tafsir) }
        try { store?.set(cacheKey(edition, page), Json.write(payload)) } catch (e: Exception) {
        }
    }

    /** Require the same page's complete identities. Keep valid old v2 cache entries, but a
     * partial/stale cache can no longer attach commentary to a different verse or lack its text. */
    fun validate(items: List<TafsirItem>, meta: MushafPage?, page: Int): List<TafsirItem> {
        val expected = meta?.takeIf { it.page == page }?.ayahs?.takeIf { it.isNotEmpty() } ?: return emptyList()
        if (items.size != expected.size ||
            items.distinctBy { it.sura to it.n }.size != items.size ||
            expected.distinctBy { it.sura to it.n }.size != expected.size) return emptyList()
        val byIdentity = items.associateBy { it.sura to it.n }
        return expected.map { verse ->
            val item = byIdentity[verse.sura to verse.n] ?: return emptyList()
            if (item.tafsir.isBlank() || verse.text.isBlank()) return emptyList()
            item.copy(surahName = verse.surah.ifBlank { item.surahName }, uthmani = verse.text)
        }
    }

    /** Join by verse identity, never position. A missing/wrong page metadata record
     * cannot validate a complete single-page commentary; fail closed. */
    fun merge(edition: JSONObject?, meta: MushafPage?, page: Int, editionId: String? = null): List<TafsirItem> {
        if (edition == null || edition.optInt("code", 0) != 200) return emptyList()
        val data = edition.optJSONObject("data") ?: return emptyList()
        if (data.optInt("number", 0) != page && (editionId != null || data.has("number"))) return emptyList()
        if (editionId != null && data.optJSONObject("edition")?.optString("identifier") != editionId) return emptyList()
        val arr = data.optJSONArray("ayahs") ?: return emptyList()
        val pageMeta = meta?.takeIf { it.page == page && it.ayahs.isNotEmpty() } ?: return emptyList()
        val out = ArrayList<TafsirItem>(arr.length())
        val seen = mutableSetOf<Pair<Int, Int>>()
        for (i in 0 until arr.length()) {
            val ta = arr.optJSONObject(i) ?: return emptyList()
            val n = ta.optInt("numberInSurah", 0)
            val text = ta.optString("text")
            if (n < 1 || text.isBlank()) return emptyList()
            val surah = ta.optJSONObject("surah")
            val explicitSura = surah?.optInt("number", 0)
            if (explicitSura != null && explicitSura !in 1..114) return emptyList()
            val global = ta.optInt("number", 0)
            val candidate = pageMeta.ayahs.filter {
                it.n == n && (explicitSura == null || it.sura == explicitSura) &&
                    (global <= 0 || it.globalNum == global)
            }.singleOrNull() ?: return emptyList()
            if (!seen.add(candidate.sura to n)) return emptyList()
            out += TafsirItem(n, candidate.sura, candidate.surah, candidate.text, text)
        }
        return validate(out, pageMeta, page)
    }

    /** Cached first; otherwise fetch and cache. A failed fetch leaves the cache alone and returns empty. */
    suspend fun load(store: WorshipStore?, page: Int, edition: String, meta: MushafPage?, http: suspend (String) -> JSONObject?): List<TafsirItem> {
        validate(runCatching { readCache(store, edition, page) }.getOrDefault(emptyList()), meta, page)
            .let { if (it.isNotEmpty()) return it }
        if (meta == null || meta.page != page || meta.ayahs.isEmpty()) return emptyList()
        val merged = try {
            merge(http(url(page, edition)), meta, page, edition)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (_: Exception) {
            emptyList()
        }
        if (merged.isNotEmpty()) writeCache(store, edition, page, merged)
        return merged
    }
}
