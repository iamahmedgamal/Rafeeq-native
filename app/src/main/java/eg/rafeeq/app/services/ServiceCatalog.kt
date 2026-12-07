package eg.rafeeq.app.services

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class ServiceFee(val label: String, val price: String?, val state: String)
data class GovernmentService(
    val id: String,
    val name: String,
    val source: String,
    val sourceTitle: String,
    val sourceUrl: String,
    val checkedAt: String,
    val online: String,
    val office: String,
    val documents: List<String>,
    val steps: List<String>,
    val fees: List<ServiceFee>,
    val note: String
)

/** Reads the complete, bundled catalogue. No network request and no fabricated fallback records. */
object ServiceCatalog {
    fun load(context: Context): List<GovernmentService> = runCatching {
        val root = JSONObject(context.assets.open("data/services.json").bufferedReader().use { it.readText() })
        val rows = root.optJSONArray("BUILTIN") ?: JSONArray()
        buildList(rows.length()) {
            for (i in 0 until rows.length()) {
                val item = rows.optJSONObject(i) ?: continue
                val id = item.optString("id").takeIf { it.isNotBlank() } ?: continue
                val name = item.optString("name").takeIf { it.isNotBlank() } ?: continue
                val feesJson = item.optJSONArray("fees") ?: JSONArray()
                val fees = buildList(feesJson.length()) {
                    for (j in 0 until feesJson.length()) {
                        val fee = feesJson.optJSONObject(j) ?: continue
                        val state = fee.optString("state", "missing")
                        // "unconfirmed" values in the source are deliberately never rendered as prices.
                        val price = fee.optString("price").takeIf {
                            it.isNotBlank() && it != "غير مؤكد" && state != "unconfirmed"
                        }
                        add(ServiceFee(fee.optString("label"), price, state))
                    }
                }
                add(GovernmentService(
                    id = id, name = name, source = item.optString("source"),
                    sourceTitle = item.optString("sourceTitle"), sourceUrl = item.optString("sourceUrl"),
                    checkedAt = item.optString("checkedAt"), online = item.optString("online"),
                    office = item.optString("office"), documents = strings(item.optJSONArray("docs")),
                    steps = strings(item.optJSONArray("steps")), fees = fees, note = item.optString("note")
                ))
            }
        }
    }.getOrDefault(emptyList())

    private fun strings(array: JSONArray?): List<String> = buildList {
        if (array == null) return@buildList
        for (i in 0 until array.length()) array.optString(i).takeIf { it.isNotBlank() }?.let(::add)
    }
}
