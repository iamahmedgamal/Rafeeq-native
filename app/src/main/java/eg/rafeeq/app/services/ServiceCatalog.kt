package eg.rafeeq.app.services

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Instinct 2026-12-09, answer 4: a price shows its SOURCE date plus our reading date. The bundled
 * data carries neither per fee yet, so [sourceDate] is nullable and the UI renders «غير مذكور»
 * when it is absent — never a guessed date. [GovernmentService.sourceDate] / [feesReadAt] are the
 * per-service equivalents (React services.js carries both); the asset on this branch has neither,
 * so both read null until the data is refreshed.
 */
data class ServiceFee(val label: String, val price: String?, val state: String, val sourceDate: String? = null)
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
    val note: String,
    val sourceDate: String? = null,
    val feesReadAt: String? = null,
    val phone: String = "",
    val link: String = ""
)

/**
 * Reads the complete catalogue: the installed dashboard diff when one exists,
 * otherwise the bundled copy (data packs, 2026-12-11). No network request on
 * screen open and no fabricated fallback records.
 */
object ServiceCatalog {
    fun load(context: Context): List<GovernmentService> = runCatching {
        val text = eg.rafeeq.app.datapacks.DataPacks.readText(context, "services")
            ?: context.assets.open("data/services.json").bufferedReader().use { it.readText() }
        val root = JSONObject(text)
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
                        // Structural guard: a whole service object nested in fees (water inside
                        // electricity in the web data) is not a fee row; skip it, never render it.
                        if (fee.has("steps") || fee.has("docs") || fee.optString("label").isBlank()) continue
                        val state = fee.optString("state", "missing")
                        // "unconfirmed" values in the source are deliberately never rendered as prices.
                        val price = fee.optString("price").takeIf {
                            it.isNotBlank() && it != "غير مؤكد" && state != "unconfirmed"
                        }
                        add(ServiceFee(
                            fee.optString("label"), price, state,
                            fee.optString("sourceDate").takeIf { it.isNotBlank() }
                        ))
                    }
                }
                // Empty services (no steps and no documents) open as a blank page; hide until complete.
                if (strings(item.optJSONArray("docs")).isEmpty() && strings(item.optJSONArray("steps")).isEmpty()) continue
                add(GovernmentService(
                    id = id, name = name, source = item.optString("source"),
                    sourceTitle = item.optString("sourceTitle"), sourceUrl = item.optString("sourceUrl"),
                    checkedAt = item.optString("checkedAt"), online = item.optString("online"),
                    office = item.optString("office"), documents = strings(item.optJSONArray("docs")),
                    steps = strings(item.optJSONArray("steps")), fees = fees, note = item.optString("note"),
                    sourceDate = item.optString("sourceDate").takeIf { it.isNotBlank() },
                    feesReadAt = item.optString("feesReadAt").takeIf { it.isNotBlank() },
                    phone = item.optString("phone").ifBlank { item.optString("hotline") },
                    link = item.optString("link")
                ))
            }
        }
    }.getOrDefault(emptyList())

    private fun strings(array: JSONArray?): List<String> = buildList {
        if (array == null) return@buildList
        for (i in 0 until array.length()) {
            when (val v = array.opt(i)) {
                is String -> v.takeIf { it.isNotBlank() }?.let(::add)
                is JSONObject -> {
                    // Docs with per-condition citations (id-card, birth-cert, criminal-record,
                    // marriage-doc, traffic-fines) are objects, not strings: optString() returns
                    // "" for them, which silently emptied the whole papers list for those
                    // services. Render "condition: text" so the condition survives.
                    val text = v.optString("text").takeIf { it.isNotBlank() } ?: continue
                    val cond = v.optString("if").takeIf { it.isNotBlank() }
                    add(if (cond != null) "$cond: $text" else text)
                }
                else -> Unit
            }
        }
    }
}
