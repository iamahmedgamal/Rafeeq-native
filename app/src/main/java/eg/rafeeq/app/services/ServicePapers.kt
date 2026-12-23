package eg.rafeeq.app.services

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * The reviewed papers catalogue: services -> cases -> papers, conditions, fees and request data.
 *
 * Why it is a second source next to [ServiceCatalog]'s BUILTIN list (main, 23 Dec): BUILTIN carries one flat `docs`
 * list per service and its cases live in [ServiceCaseFlows]'s Kotlin, which is why a case could open on nothing and
 * why «بطاقة 15 سنة وأكثر» showed twelve entries most of which are not papers. The reviewed catalogue states the
 * case, its papers, its conditions, its fees and its request data separately, for 106 services and 149 cases.
 *
 * Nothing here invents a value: an absent field stays absent, and a case with no papers must carry the reason
 * (`notice`, or `noDocs` on the case or its service) - `scripts/apply-gemini-overlay.py` refuses to ship one that
 * does not, and ServicePapersDataTest walks every case to keep it that way.
 */
data class ServiceCasePapers(
    val id: String,
    val label: String,
    val notice: String? = null,
    val papers: List<ServicePaper> = emptyList(),
    val conditions: List<ServiceCondition> = emptyList(),
    /** Values the request needs (the national number, the new governorate) - not documents anyone submits. */
    val dataFields: List<ServicePaper> = emptyList(),
    val fees: List<ServiceFee> = emptyList(),
    val feesNote: String? = null,
    /** "reference" (nothing to file) or "gap" (papers exist, not extracted). */
    val noDocs: String? = null,
    val noDocsLine: String? = null,
)

object ServicePapers {

    private const val ASSET = "data/services-papers-v1.json"

    @Volatile private var cached: Map<String, List<ServiceCasePapers>>? = null

    /** Every case of every service, keyed by service id. Parsed once per process; the file is ~500KB. */
    fun load(context: Context): Map<String, List<ServiceCasePapers>> {
        cached?.let { return it }
        val parsed = runCatching {
            val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
            parse(JSONObject(text))
        }.getOrDefault(emptyMap())
        cached = parsed
        return parsed
    }

    /** The cases of one service, or an empty list when the reviewed catalogue does not cover it. */
    fun casesFor(context: Context, serviceId: String): List<ServiceCasePapers> =
        load(context)[serviceId].orEmpty()

    fun parse(root: JSONObject): Map<String, List<ServiceCasePapers>> {
        val rows = root.optJSONArray("services") ?: return emptyMap()
        val out = LinkedHashMap<String, List<ServiceCasePapers>>(rows.length())
        for (i in 0 until rows.length()) {
            val s = rows.optJSONObject(i) ?: continue
            val id = s.optString("id").takeIf { it.isNotBlank() } ?: continue
            out[id] = cases(s.optJSONArray("cases"))
        }
        return out
    }

    private fun cases(array: JSONArray?): List<ServiceCasePapers> = buildList {
        if (array == null) return@buildList
        for (i in 0 until array.length()) {
            val c = array.optJSONObject(i) ?: continue
            val id = c.optString("id").takeIf { it.isNotBlank() } ?: continue
            add(
                ServiceCasePapers(
                    id = id,
                    label = c.optString("label"),
                    notice = c.optString("notice").takeIf { it.isNotBlank() },
                    papers = papers(c.optJSONArray("papers")),
                    conditions = conditions(c.optJSONArray("conditions")),
                    dataFields = papers(c.optJSONArray("dataFields")),
                    fees = fees(c.optJSONArray("fees")),
                    feesNote = c.optString("feesNote").takeIf { it.isNotBlank() },
                    noDocs = c.optString("noDocs").takeIf { it.isNotBlank() },
                    noDocsLine = c.optString("noDocsLine").takeIf { it.isNotBlank() },
                )
            )
        }
    }

    private fun papers(array: JSONArray?): List<ServicePaper> = buildList {
        if (array == null) return@buildList
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val name = o.optString("name").takeIf { it.isNotBlank() } ?: continue
            add(
                ServicePaper(
                    name = name,
                    kind = o.optString("kind"),
                    whenText = o.optString("when").takeIf { it.isNotBlank() },
                    what = o.optString("what"),
                    from = o.optString("from"),
                    how = o.optString("how"),
                    fee = o.optString("fee").takeIf { it.isNotBlank() },
                    source = o.optString("source"),
                    readAt = o.optString("readAt"),
                )
            )
        }
    }

    private fun conditions(array: JSONArray?): List<ServiceCondition> = buildList {
        if (array == null) return@buildList
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val text = o.optString("text").takeIf { it.isNotBlank() } ?: continue
            add(ServiceCondition(kind = o.optString("kind"), text = text))
        }
    }

    private fun fees(array: JSONArray?): List<ServiceFee> = buildList {
        if (array == null) return@buildList
        for (i in 0 until array.length()) {
            val f = array.optJSONObject(i) ?: continue
            val label = f.optString("label").takeIf { it.isNotBlank() } ?: continue
            val state = when (val raw = f.optString("state", "missing")) {
                "notPublished", "not_published" -> "not_published"
                else -> raw
            }
            add(
                ServiceFee(
                    label = label,
                    price = f.optString("price").takeIf { it.isNotBlank() && !f.isNull("price") },
                    state = state,
                    sourceDate = f.optString("sourceDate").takeIf { it.isNotBlank() },
                    sourceUrl = f.optString("source"),
                )
            )
        }
    }
}
