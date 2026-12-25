package eg.rafeeq.app.search

import android.content.Context
import eg.rafeeq.app.R
import eg.rafeeq.app.assistant.AssistantDataLoader
import eg.rafeeq.app.i18n.ProductsSearchAssistantChrome
import eg.rafeeq.app.worship.WorshipData
import eg.rafeeq.trains.EnrArabicNames
import eg.rafeeq.trains.EnrStations
import org.json.JSONObject

/**
 * The index the search box reads: everything the app already holds on the phone. Services and schools from the bundled
 * assets, metro and train stations from the bundled transit data, the surahs from the mushaf's own list.
 *
 * Products come from the bundled seed catalogue (the same 375 rows the products screen opens with), because the
 * home field promises «منتج» and a promise the index cannot keep is a dead end. There is no places list, so that
 * group does not appear - a group with nothing in it is never shown rather than shown empty.
 */
object SearchItems {
    // Built once per process and kept: the sources are bundled assets, so a
    // second open of the search box must not re-read ~2.3MB of JSON and
    // re-parse services/schools/products/transit again. [invalidate] exists
    // for a future pack-driven source; nothing calls it yet.
    @Volatile private var cache: Pair<String, List<SearchItem>>? = null
    // Titles are built through tr() («محطة», «سورة», «أتوبيس»), so a cache built in one language would
    // keep serving that language's titles after a switch until the process died. Key the cache by it.
    // The language and the list it was built in travel as one value (main, 25 Dec): two volatiles written one after
    // the other let a reader pair the new list with the old language.

    fun invalidate() { cache = null }

    fun build(ctx: Context): List<SearchItem> {
        val lang = eg.rafeeq.app.i18n.Strings.lang
        cache?.let { (cachedFor, list) -> if (cachedFor == lang) return list }
        return synchronized(this) {
            val hit = cache
            if (hit != null && hit.first == lang) hit.second
            else buildFresh(ctx).also { if (it.isNotEmpty()) cache = lang to it }
        }
    }

    private fun buildFresh(ctx: Context): List<SearchItem> {
        val items = ArrayList<SearchItem>(2200)
        val servicesJson = asset(ctx, "data/services.json")
        val schoolsJson = asset(ctx, "data/schools.json")
        val transitJson = raw(ctx, R.raw.transit_data)

        for (s in AssistantDataLoader.services(servicesJson)) {
            items += SearchItem("الخدمات", s.name, "دليل الخدمات الحكومية", "service:${s.id}")
        }
        for (name in stations(transitJson, "METRO_STATIONS")) {
            // Latin keywords from the documented station table
            // («حلوان» → Helwan); no station carries a guessed spelling.
            items += SearchItem(
                "المواصلات", "${ProductsSearchAssistantChrome.tr("محطة")} $name", "مترو الأنفاق", "transit",
                "metro station محطة مترو ${SearchAliases.latinName(name)}",
            )
        }
        for (name in stations(transitJson, "TRAIN_STATIONS")) {
            items += SearchItem(
                "المواصلات", name, "محطة قطار", "transit",
                "train station محطة قطار ${enrLatinFor(name)}",
            )
        }
        // Every bookable ENR station under ENR's own English name, so an
        // English user typing "Aswan" or "Luxor" reaches the station even
        // though its title is Arabic. The 22 major stations above keep
        // their fuller Arabic titles; these rows are the catalogue itself.
        for (station in EnrStations.ALL) {
            items += SearchItem(
                "المواصلات", EnrArabicNames.displayName(station.ar), "محطة قطار", "transit",
                "train station محطة قطار ${station.en.lowercase()}",
            )
        }
        for (name in AssistantDataLoader.schoolNames(schoolsJson)) {
            items += SearchItem("المدارس", name, "دليل المدارس", "schools")
        }
        for (surah in WorshipData.SURAHS) {
            items += SearchItem(
                "المصحف", "${ProductsSearchAssistantChrome.tr("سورة")} ${surah.name}", "مصحف رفيق", "worship",
                "surah chapter quran سورة ${surah.number}",
            )
        }
        // Reciters are proper names and stay Arabic as titles; the Latin
        // words an English user types come from each reciter's own id and
        // audio-base slug, plus the concept words themselves, so "Reciter",
        // "Reader" and "Sudais" all land here.
        for (reciter in WorshipData.RECITERS) {
            items += SearchItem(
                "المصحف", reciter.name, "القارئ", "worship",
                "reciter reader quran recitation tilawa قارئ تلاوة " +
                    SearchAliases.reciterKeywords(reciter.id, WorshipData.RECITER_URLS[reciter.id]),
            )
        }
        // A screen's own name opens the screen: «مواقيت الصلاة» and «القبلة» found nothing
        // while the worship lane held every one of these screens.
        items += SearchItem("المصحف", "مواقيت الصلاة", ProductsSearchAssistantChrome.tr("الفجر والظهر والعصر والمغرب والعشاء"), "worship", "وقت الاذان اذان صلاة اليوم prayer times adhan salah")
        items += SearchItem("المصحف", "اتجاه القبلة", "بوصلة القبلة والكعبة", "worship", "قبلة بوصلة الكعبة مكة qibla compass kaaba mecca")
        items += SearchItem("المصحف", "الأذكار", "حصن المسلم", "worship", "اذكار أذكار الصباح المساء adhkar morning evening")
        items += SearchItem("المصحف", ProductsSearchAssistantChrome.tr("راديو القرآن"), "استماع وتلاوة", "worship", "راديو اذاعة استماع تلاوة قران radio quran recitation listen")
        for (row in products(asset(ctx, "data/products.json"))) {
            items += SearchItem("المنتجات", row.first, "دليل المنتجات", "products", row.second)
        }
        items += emergencyItems()
        items += transitItems(transitJson)
        return items
    }

    /** Emergency numbers open the emergency lane; the number itself is in the title so «122» finds it. */
    internal fun emergencyItems(): List<SearchItem> =
        listOf(SearchItem("الطوارئ", "أرقام الطوارئ", "نجدة وإسعاف ومطافئ — اتصال مباشر", "emergency", "طوارئ نجدة اسعاف مطافي حريق شرطة")) +
        AssistantDataLoader.EMERGENCY.map { (name, number) ->
            SearchItem("الطوارئ", "$name $number", "أرقام الطوارئ — اتصال مباشر", "emergency", "طوارئ $name $number")
        }

    /**
     * Buses, microbus stands, LRT/monorail and BRT stations from the same
     * bundled transit file the metro/train stations already come from — one
     * parse, no extra file read. Targets carry the transit sub-tab
     * («transit:buses») so a hit lands on its own section, not the metro.
     * Section rows come first so «ميكروباص» or «ترددي» opens the section
     * itself, not only a station inside it.
     */
    internal fun transitItems(transitJson: String?): List<SearchItem> {
        val root = try { JSONObject(transitJson ?: "{}") } catch (e: Exception) { return emptyList() }
        val out = ArrayList<SearchItem>(700)
        out += SearchItem("المواصلات", "أتوبيسات النقل العام", "خطوط الأتوبيس والمسارات", "transit:buses", "اتوبيس نقل عام خطوط bus public transport routes")
        out += SearchItem("المواصلات", "مواقف وميكروباص", "المواقف وخطوط الميكروباص", "transit:stands", "ميكروباص موقف مواقف microbus stand terminal")
        out += SearchItem("المواصلات", "قطار العاصمة LRT", "القطار الكهربائي الخفيف", "transit:lrt", "قطار العاصمة lrt كهربائي خفيف light rail capital train")
        out += SearchItem("المواصلات", "الأتوبيس الترددي BRT", "الطريق الدائري", "transit:brt", "ترددي brt دائري bus rapid transit ring road")
        root.optJSONArray("PUBLIC_BUSES")?.let { arr ->
            for (i in 0 until arr.length()) {
                val row = arr.optJSONObject(i) ?: continue
                val no = row.optString("no").trim().takeIf { it.isNotEmpty() } ?: continue
                val from = row.optString("from").trim(); val to = row.optString("to").trim()
                out += SearchItem(
                    "المواصلات", "${ProductsSearchAssistantChrome.tr("أتوبيس")} $no",
                    if (from.isNotEmpty() && to.isNotEmpty()) "$from ← $to" else "النقل العام",
                    "transit:buses",
                    "اتوبيس نقل عام $no $from $to ${row.optString("route")}",
                )
            }
        }
        root.optJSONArray("MICROBUS_HUBS")?.let { arr ->
            for (i in 0 until arr.length()) {
                val row = arr.optJSONObject(i) ?: continue
                val hub = row.optString("hub").trim().takeIf { it.isNotEmpty() } ?: continue
                val routes = row.optJSONArray("routes")?.let { r ->
                    (0 until r.length()).mapNotNull { r.optString(it).trim().takeIf { v -> v.isNotEmpty() } }
                } ?: emptyList()
                out += SearchItem(
                    "المواصلات", hub,
                    ProductsSearchAssistantChrome.tr("موقف ميكروباص") + row.optString("city").trim().takeIf { it.isNotEmpty() }?.let { " — $it" }.orEmpty(),
                    "transit:stands",
                    "microbus stand terminal ميكروباص موقف ${SearchAliases.latinName(hub)} " + routes.joinToString(" "),
                )
            }
        }
        root.optJSONArray("LRT_AND_MONORAIL")?.let { arr ->
            for (i in 0 until arr.length()) {
                val line = arr.optJSONObject(i) ?: continue
                val id = line.optString("id").trim()
                val label = when (id) {
                    "lrt" -> "قطار العاصمة LRT"
                    "monorail_east" -> "مونوريل شرق النيل"
                    "monorail_west" -> "مونوريل غرب النيل"
                    else -> line.optString("name").trim().takeIf { it.isNotEmpty() } ?: continue
                }
                val target = if (id == "lrt") "transit:lrt" else "transit:monorail"
                val stations = line.optJSONArray("stations") ?: continue
                for (j in 0 until stations.length()) {
                    val name = stations.optJSONObject(j)?.optString("name")?.trim()
                        ?.takeIf { it.isNotEmpty() } ?: continue
                    out += SearchItem("المواصلات", "${ProductsSearchAssistantChrome.tr("محطة")} $name", label, target, "$label $name محطة station ${SearchAliases.latinName(name)}")
                }
            }
        }
        root.optJSONObject("BRT_ROUTE")?.optJSONArray("stations")?.let { arr ->
            for (i in 0 until arr.length()) {
                val name = arr.optString(i).trim().takeIf { it.isNotEmpty() } ?: continue
                out += SearchItem("المواصلات", "${ProductsSearchAssistantChrome.tr("محطة")} $name", "الأتوبيس الترددي BRT", "transit:brt", "ترددي brt $name محطة station ${SearchAliases.latinName(name)}")
            }
        }
        return out
    }

    private fun asset(ctx: Context, path: String): String? =
        try { ctx.assets.open(path).bufferedReader().use { it.readText() } } catch (e: Exception) { null }

    private fun raw(ctx: Context, id: Int): String? =
        try { ctx.resources.openRawResource(id).bufferedReader().use { it.readText() } } catch (e: Exception) { null }

    /** (name, brand/English/alias keywords) per product; unreadable data is no products, never a crash. */
    private fun products(json: String?): List<Pair<String, String>> {
        return try {
            // `data/products.json` is the generated catalogue now and carries its rows under `items`; the older
            // hand-built seed carried them under `EGYPT_PRODUCTS_SEED`. Reading only the old key would have made the
            // search find nothing while the directory listed 6,670 products - the file moved, so the reader moves
            // with it (Ahmed, 20 Dec 2026).
            val root = JSONObject(json ?: "{}")
            val arr = root.optJSONArray("items") ?: root.optJSONArray("EGYPT_PRODUCTS_SEED") ?: return emptyList()
            (0 until arr.length()).mapNotNull { i ->
                val row = arr.optJSONObject(i) ?: return@mapNotNull null
                val name = row.optString("name").trim().takeIf { it.isNotEmpty() } ?: return@mapNotNull null
                val aliases = row.optJSONArray("aliases")?.let { a ->
                    (0 until a.length()).mapNotNull { a.optString(it).trim().takeIf { v -> v.isNotEmpty() } }
                } ?: emptyList()
                val keywords = (listOf(row.optString("brand"), row.optString("nameEn"), row.optString("parent"), "مقاطعة منتجات") + aliases)
                    .filter { it.isNotBlank() }.joinToString(" ")
                name to keywords
            }
        } catch (e: Exception) { emptyList() }
    }

    /**
     * ENR's own English name for a major-station title that contains the
     * catalogue name («محطة قطار بنها» → "banha"). Titles ENR does not sell
     * (الإسماعيلية، السويس، مرسى مطروح) fall back to the documented
     * [StationLatinNames] spelling, never a guessed one.
     */
    internal fun enrLatinFor(title: String): String =
        EnrStations.ALL.firstOrNull { station ->
            title.contains(station.ar) || title.contains(EnrArabicNames.displayName(station.ar))
        }?.en?.lowercase()?.takeIf { it.isNotEmpty() }
            ?: SearchAliases.latinName(title)

    private fun stations(transitJson: String?, key: String): List<String> {
        return try {
            val arr = JSONObject(transitJson ?: "{}").optJSONArray(key) ?: return emptyList()
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.optString("name")?.trim()?.takeIf { it.isNotEmpty() }
            }
        } catch (e: Exception) { emptyList() }
    }
}
