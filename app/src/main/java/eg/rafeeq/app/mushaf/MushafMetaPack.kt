package eg.rafeeq.app.mushaf

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.zip.GZIPInputStream

/**
 * The ayah metadata for all 604 pages, bundled in the APK (main, 25 Dec).
 *
 * Before this, the page's ayah list came from the AlQuran Cloud API at every page open and lived in memory only
 * (`MushafReader.meta`, cleared on the next page). Two real defects came out of that one fact:
 *  - the install page promises the Mushaf works offline, and it did for the pages and not for the ayahs: a long
 *    press on a page that had not been opened online answered with nothing;
 *  - `meta?.ayahs ?: return` returned silently, so the press looked broken instead of unanswered.
 *
 * The measured cost of carrying it: the whole Quran's ayah text is 1,568,722 bytes of JSON and 315,992 bytes
 * gzipped (6,236 ayahs, 604 pages, 114 surah names, measured from the same API the app was already calling). That is
 * smaller than one page image, so it ships in the APK as [ASSET] and is parsed once per process.
 *
 * The API stays as the fallback for a page this pack does not carry: [MushafWiring] asks the pack first and only
 * reaches the network when the pack has nothing for that page. Nothing here is invented: `j`, `fs` and every ayah
 * come from the API's own page grouping, and a page whose list is empty is left OUT of the map rather than carried
 * as an empty page, so the caller's "no metadata" state still exists for a genuinely missing page.
 */
object MushafMetaPack {

    /**
     * The bundled file: `{"v":1,"names":[114 surah names],"pages":[{"j":juz,"fs":firstSura,"a":[{s,n,g,t}...]}, ...]}`.
     * The surah names sit once at the top instead of once per ayah, and every ayah still carries the name of the
     * surah it belongs to, including on a page that spans a surah boundary.
     */
    const val ASSET = "data/mushaf-meta-v1.json.gz"

    /** Bumped only when the file's shape changes; the file name carries the same number. */
    const val VERSION = 1

    @Volatile private var cache: Map<Int, MushafAyahinfo.PageMeta>? = null

    /**
     * The whole pack, parsed once. An unreadable or absent asset yields an empty map - the caller falls back to the
     * network, which is exactly the behaviour before the pack existed, never a crash on a screen that must open.
     */
    fun load(context: Context): Map<Int, MushafAyahinfo.PageMeta> {
        cache?.let { return it }
        return synchronized(this) {
            cache ?: runCatching {
                val bytes = context.assets.open(ASSET).use { it.readBytes() }
                val json = GZIPInputStream(bytes.inputStream()).bufferedReader(Charsets.UTF_8).use { it.readText() }
                parse(json)
            }.getOrDefault(emptyMap()).also { if (it.isNotEmpty()) cache = it }
        }
    }

    /** One page's metadata, or null when the pack does not carry it (the caller then asks the network). */
    fun page(context: Context, page: Int): MushafAyahinfo.PageMeta? = load(context)[page]

    /**
     * Pure parse, no Context and no Android: the unit test reads the shipped asset and runs this, so a pack that lost
     * a page or an ayah fails the build instead of failing a long press on someone's phone.
     */
    fun parse(json: String): Map<Int, MushafAyahinfo.PageMeta> {
        val root = runCatching { JSONObject(json) }.getOrNull() ?: return emptyMap()
        val pages = root.optJSONArray("pages") ?: return emptyMap()
        val names = surahNames(root.optJSONArray("names"))
        val out = LinkedHashMap<Int, MushafAyahinfo.PageMeta>(pages.length())
        for (i in 0 until pages.length()) {
            val o = pages.optJSONObject(i) ?: continue
            val ayahs = ayahs(o.optJSONArray("a"), names)
            // An empty page is not carried: the reader's "this page has no metadata" state must stay reachable.
            if (ayahs.isEmpty()) continue
            val first = ayahs.first()
            val declared = o.optInt("fs", 0)
            out[i + 1] = MushafAyahinfo.PageMeta(
                page = i + 1,
                juz = o.optInt("j", 0),
                firstSurah = if (declared in 1..114) declared else first.sura,
                firstSurahNameAr = names[first.sura].orEmpty().ifBlank { first.surahNameAr },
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
     * The page's ayahs, each carrying the name of the surah it belongs to. A page that spans a surah boundary gets the
     * next surah's own name on the ayahs that start it: taking the page's first surah for all of them would name the
     * wrong surah on the last ayah of the page, which is what the reader prints in the resume line.
     */
    private fun ayahs(array: JSONArray?, names: Map<Int, String>): List<MushafAyahinfo.PageAyah> {
        if (array == null) return emptyList()
        val list = ArrayList<MushafAyahinfo.PageAyah>(array.length())
        for (i in 0 until array.length()) {
            val a = array.optJSONObject(i) ?: continue
            val sura = a.optInt("s", 0)
            val n = a.optInt("n", 0)
            val text = a.optString("t")
            if (sura !in 1..114 || n < 1 || text.isBlank()) continue
            list.add(
                MushafAyahinfo.PageAyah(
                    numberInSurah = n,
                    sura = sura,
                    surahNameAr = a.optString("nm").ifBlank { names[sura].orEmpty() },
                    globalNumber = a.optInt("g", 0),
                    text = text,
                )
            )
        }
        return list
    }
}
