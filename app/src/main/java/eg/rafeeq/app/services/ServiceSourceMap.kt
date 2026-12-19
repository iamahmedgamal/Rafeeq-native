package eg.rafeeq.app.services

import android.content.Context
import org.json.JSONObject

/**
 * Line-by-line service source map, ported from web `src/data/serviceSourceMap.json`
 * (rendered by `components/SourcesPage.jsx` inside «حسابي» > «كل المصادر»).
 * The bundled asset `data/serviceSourceMap.json` is a byte copy of the web JSON —
 * the one place a document line's source is written. A line with no recorded page
 * stays visibly unsourced; nothing here fills a missing citation with a plausible one.
 */
data class SourcePage(val url: String, val title: String, val readDate: String)
data class KeptLine(val text: String, val sources: List<SourcePage>)
data class ServiceSourceEntry(
    val id: String,
    val page: SourcePage?,
    val lines: List<KeptLine>,
    /** Web `screenKept`: the note shown when the map holds no document lines for the service. */
    val screenKept: String = ""
) {
    val sourcedLines: Int get() = lines.count { it.sources.isNotEmpty() }
}

object ServiceSourceMap {
    @Volatile private var cached: Map<String, ServiceSourceEntry>? = null

    fun load(context: Context): Map<String, ServiceSourceEntry> {
        cached?.let { return it }
        return synchronized(this) {
            cached ?: runCatching {
                val text = context.assets.open("data/serviceSourceMap.json").bufferedReader().use { it.readText() }
                parse(text)
            }.getOrDefault(emptyMap()).also { if (it.isNotEmpty()) cached = it }
        }
    }

    fun parse(text: String): Map<String, ServiceSourceEntry> {
        val services = JSONObject(text).optJSONObject("services") ?: return emptyMap()
        val out = LinkedHashMap<String, ServiceSourceEntry>()
        val ids = services.keys()
        while (ids.hasNext()) {
            val id = ids.next()
            val entry = services.optJSONObject(id) ?: continue
            val pageJson = entry.optJSONObject("page")
            val page = pageJson?.let {
                val url = it.optString("url").takeIf { u -> u.startsWith("https://") } ?: return@let null
                SourcePage(url, it.optString("title"), it.optString("readDate"))
            }
            val kept = entry.optJSONArray("kept")
            val lines = buildList {
                if (kept != null) for (i in 0 until kept.length()) {
                    val line = kept.optJSONObject(i) ?: continue
                    val lineText = line.optString("text").takeIf { it.isNotBlank() } ?: continue
                    val srcs = line.optJSONArray("sources")
                    val sources = buildList {
                        if (srcs != null) for (j in 0 until srcs.length()) {
                            val s = srcs.optJSONObject(j) ?: continue
                            val url = s.optString("url").takeIf { it.startsWith("https://") } ?: continue
                            add(SourcePage(url, s.optString("title"), s.optString("readDate")))
                        }
                    }
                    add(KeptLine(lineText, sources))
                }
            }
            out[id] = ServiceSourceEntry(id, page, lines, entry.optString("screenKept"))
        }
        return out
    }

    /** Host of a source URL, www stripped — the web row names the site, never the word «source». */
    fun hostOf(url: String): String =
        runCatching { java.net.URI(url).host?.removePrefix("www.")?.lowercase() ?: "" }.getOrDefault("")

    /** Portal/directory hosts are not the body's own page (web `officialLinks.js` CATALOGUES). */
    fun catalogueName(host: String): String = when {
        host == "psm.gov.eg" || host.endsWith(".psm.gov.eg") -> "دليل الخدمات العامة"
        host == "digital.gov.eg" || host.endsWith(".digital.gov.eg") -> "بوابة مصر الرقمية"
        host == "khadamatmisr.gov.eg" || host.endsWith(".khadamatmisr.gov.eg") -> "مركز خدمات مصر"
        else -> ""
    }

    fun isDate(value: String): Boolean = Regex("^\\d{4}-\\d{2}-\\d{2}$").matches(value)

    /** «9 ديسمبر 2026» from an ISO date; anything else prints as-is rather than inventing a day. */
    fun arDate(iso: String): String {
        if (!isDate(iso)) return iso
        // The same twelve names as everywhere else, through the one formatter that translates them: this line
        // printed Arabic month names in the English build because its copy never called tr().
        val (y, m, d) = iso.split("-").map { it.toInt() }
        return eg.rafeeq.app.i18n.GregorianMonths.dateAr(d, m, y) ?: iso
    }
}
