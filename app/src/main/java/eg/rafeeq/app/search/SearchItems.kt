package eg.rafeeq.app.search

import android.content.Context
import eg.rafeeq.app.R
import eg.rafeeq.app.assistant.AssistantDataLoader
import eg.rafeeq.app.worship.WorshipData
import org.json.JSONObject

/**
 * The index the search box reads: everything the app already holds on the phone. Services and schools from the bundled
 * assets, metro and train stations from the bundled transit data, the surahs from the mushaf's own list.
 *
 * Products have no bundled catalogue (the products screen holds the person's own suggestions), and there is no places
 * list, so those groups do not appear - a group with nothing in it is never shown rather than shown empty.
 */
object SearchItems {
    fun build(ctx: Context): List<SearchItem> {
        val items = ArrayList<SearchItem>(1400)
        val servicesJson = asset(ctx, "data/services.json")
        val schoolsJson = asset(ctx, "data/schools.json")
        val transitJson = raw(ctx, R.raw.transit_data)

        for (s in AssistantDataLoader.services(servicesJson)) {
            items += SearchItem("الخدمات", s.name, "دليل الخدمات الحكومية", "services:${s.id}")
        }
        for (name in stations(transitJson, "METRO_STATIONS")) {
            items += SearchItem("المواصلات", "محطة $name", "مترو الأنفاق", "transit")
        }
        for (name in stations(transitJson, "TRAIN_STATIONS")) {
            items += SearchItem("المواصلات", name, "محطة قطار", "transit")
        }
        for (name in AssistantDataLoader.schoolNames(schoolsJson)) {
            items += SearchItem("المدارس", name, "دليل المدارس", "schools")
        }
        for (surah in WorshipData.SURAHS) {
            items += SearchItem("المصحف", "سورة ${surah.name}", "مصحف رفيق", "worship")
        }
        return items
    }

    private fun asset(ctx: Context, path: String): String? =
        try { ctx.assets.open(path).bufferedReader().use { it.readText() } } catch (e: Exception) { null }

    private fun raw(ctx: Context, id: Int): String? =
        try { ctx.resources.openRawResource(id).bufferedReader().use { it.readText() } } catch (e: Exception) { null }

    private fun stations(transitJson: String?, key: String): List<String> {
        return try {
            val arr = JSONObject(transitJson ?: "{}").optJSONArray(key) ?: return emptyList()
            (0 until arr.length()).mapNotNull { i ->
                arr.optJSONObject(i)?.optString("name")?.trim()?.takeIf { it.isNotEmpty() }
            }
        } catch (e: Exception) { emptyList() }
    }
}
