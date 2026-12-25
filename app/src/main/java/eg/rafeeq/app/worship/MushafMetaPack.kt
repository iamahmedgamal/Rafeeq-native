package eg.rafeeq.app.worship

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.zip.GZIPInputStream

/**
 * The ayah text for all 604 pages, bundled in the APK (main, 25 Dec).
 *
 * Before this the page's text came from the AlQuran Cloud API the first time the page was opened, and was cached
 * per page in the store afterwards - so a page never opened online had no text at all, and the reader's long press
 * on it resolved nothing. Measured cost of carrying the whole Quran's text: 1,568,722 bytes of JSON, 315,992
 * gzipped, 6,236 ayahs, 114 surah names - less than one page image, and the APK grew by 1,177 bytes because the
 * asset is already compressed.
 *
 * This is the FIRST source for every page: [MushafPageFetch]'s per-page store cache still wins when it has a page
 * (so a corrected page can be carried without a rebuild), and the network stays as the last fallback for a page
 * this pack does not carry. A page whose list is empty is left OUT of the map rather than carried empty, so the
 * reader's "no text for this page" state stays reachable instead of being pretended away.
 */
object MushafMetaPack {

    /** `{"v":1,"names":[114 surah names],"pages":[{"j":juz,"fs":firstSura,"a":[{s,n,g,t}...]}, ...]}`. */
    const val ASSET = "data/mushaf-meta-v1.json.gz"

    /** Bumped only when the file's shape changes; the file name carries the same number. */
    const val VERSION = 1

    @Volatile private var cache: Map<Int, MushafPage>? = null

    /** The whole pack, parsed once per process. An unreadable asset yields an empty map, never a crash. */
    fun load(context: Context): Map<Int, MushafPage> {
        cache?.let { return it }
        return synchronized(this) {
            cache ?: runCatching {
                val bytes = context.applicationContext.assets.open(ASSET).use { it.readBytes() }
                val json = GZIPInputStream(bytes.inputStream()).bufferedReader(Charsets.UTF_8).use { it.readText() }
                parse(json)
            }.getOrDefault(emptyMap()).also { if (it.isNotEmpty()) cache = it }
        }
    }

    /** One page's text, or null when the pack does not carry it (the caller then asks the network). */
    fun page(context: Context, page: Int): MushafPage? = load(context)[page]

    /**
     * Pure parse, no Context and no Android: the unit test reads the shipped asset and runs this, so a pack that
     * lost a page or an ayah fails the build instead of failing a long press on someone's phone.
     */
    fun parse(json: String): Map<Int, MushafPage> {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyMap()
        val pages = root.optJSONArray("pages") ?: return emptyMap()
        val names = surahNames(root.optJSONArray("names"))
        val out = LinkedHashMap<Int, MushafPage>(pages.length())
        for (i in 0 until pages.length()) {
            val o = pages.optJSONObject(i) ?: continue
            val ayahs = ayahs(o.optJSONArray("a"), names)
            if (ayahs.isEmpty()) continue
            val first = ayahs.first()
            val declared = o.optInt("fs", 0)
            val surahNum = if (declared in 1..114) declared else first.sura
            out[i + 1] = MushafPage(
                page = i + 1,
                juz = o.optInt("j", 0).takeIf { it in 1..30 } ?: MushafIndex.juzForPage(i + 1),
                surahNum = surahNum,
                surahName = names[surahNum].orEmpty().ifBlank { first.surah },
                ayahs = ayahs,
            )
        }
        return out
    }

    /** Surah number (1..114) to its printed name, from the pack's own table. */
    private fun surahNames(array: JSONArray?): Map<Int, String> {
        if (array == null) return emptyMap()
        val out = HashMap<Int, String>(array.length())
        for (i in 0 until array.length()) {
            val name = array.optString(i)
            if (name.isNotBlank()) out[i + 1] = name
        }
        return out
    }

    /**
     * The page's ayahs, each carrying the name of the surah it belongs to: 51 of the 604 pages cross a surah
     * boundary, and taking the page's first surah for all of them would print the wrong name on the rest.
     */
    private fun ayahs(array: JSONArray?, names: Map<Int, String>): List<PageAyah> {
        if (array == null) return emptyList()
        val list = ArrayList<PageAyah>(array.length())
        for (i in 0 until array.length()) {
            val a = array.optJSONObject(i) ?: continue
            val sura = a.optInt("s", 0)
            val n = a.optInt("n", 0)
            val text = a.optString("t")
            if (sura !in 1..114 || n < 1 || text.isBlank()) continue
            list.add(
                PageAyah(
                    n = n,
                    sura = sura,
                    surah = a.optString("nm").ifBlank { names[sura].orEmpty() },
                    globalNum = a.optInt("g", 0),
                    text = text,
                )
            )
        }
        return list
    }
}
