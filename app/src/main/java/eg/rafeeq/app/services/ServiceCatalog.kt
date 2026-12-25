package eg.rafeeq.app.services

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import eg.rafeeq.app.core.ArabicDigits.latinDigits

/**
 * Instinct 2026-12-09, answer 4: a price shows its SOURCE date plus our reading date. The bundled
 * data carries neither per fee yet, so [sourceDate] is nullable and the UI renders «غير مذكور»
 * when it is absent — never a guessed date. [GovernmentService.sourceDate] / [feesReadAt] are the
 * per-service equivalents (React services.js carries both); the asset on this branch has neither,
 * so both read null until the data is refreshed.
 */
data class ServiceFee(val label: String, val price: String?, val state: String, val sourceDate: String? = null, val sourceUrl: String = "", val verdictText: String = "")
/**
 * One paper a person actually submits (main/Ahmed, 23 Dec: «الورقة ≠ الشرط»). The catalogue used to carry a flat
 * `docs` list that mixed papers with case conditions, so «بطاقة 15 سنة وأكثر» showed twelve entries most of which
 * nobody can prepare. A paper now carries its own detail — where it comes from, how it is submitted, which cases
 * need it — so tapping it opens something real instead of nothing.
 */
data class ServicePaper(
    val name: String,
    /** form · copy · issued · photo — how the paper is obtained, for the detail screen. */
    val kind: String = "",
    /** The condition that decides whether this paper applies, when the data names one. */
    val whenText: String? = null,
    val what: String = "",
    val from: String = "",
    val how: String = "",
    val fee: String? = null,
    /** Case ids that need this paper; empty means it applies to the service as a whole. */
    val cases: List<String> = emptyList(),
    val source: String = "",
    val readAt: String = "",
)

/** A condition that applies to a case — never a paper, and never drawn as a checklist row. */
data class ServiceCondition(val kind: String = "", val text: String = "")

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
    val link: String = "",
    /** "reference" = nothing to file (tariff/ceiling/digital reference); "gap" = papers exist, not extracted. */
    val noDocs: String = "",
    val noDocsLine: String = "",
    /** Web `sourceNote`: shown on the «كل المصادر» row when the map page needs qualifying. */
    val sourceNote: String = "",
    /** The real papers, with their details; `documents` stays the names the existing checklist reads. */
    val papers: List<ServicePaper> = emptyList(),
    /** The case conditions that used to be mixed into `documents`. */
    val conditions: List<ServiceCondition> = emptyList(),
)

/**
 * Reads the complete catalogue: the installed dashboard diff when one exists,
 * otherwise the bundled copy (data packs, 2026-12-11). No network request on
 * screen open and no fabricated fallback records.
 */
object ServiceCatalog {
    // Process cache keyed by installed pack identity (558KB asset):
    // re-entry must not re-parse; a mid-process dashboard diff still lands.
    // One field, not two (main, 25 Dec): the key and the value it belongs to were separate volatiles written one
    // after the other, so a reader on another thread could pair the new value with the old key.
    @Volatile private var cache: Pair<String, List<GovernmentService>>? = null

    fun load(context: Context): List<GovernmentService> {
        val key = eg.rafeeq.app.datapacks.DataPacks.installedVersion(context, "services").toString() +
            ":" + eg.rafeeq.app.datapacks.DataPacks.installedHash(context, "services")
        cache?.let { (k, list) -> if (k == key) return list }
        return synchronized(this) {
            val hit = cache
            if (hit != null && hit.first == key) hit.second
            else loadFresh(context).also { if (it.isNotEmpty()) cache = key to it }
        }
    }

    private fun loadFresh(context: Context): List<GovernmentService> = runCatching {
        // readInstalledText first: a dashboard publish arrives as a hash-versioned document, and readText only
        // understands the int-version pointer over the bundled copy — so the publish was installed and then never
        // read (main, 19 Dec).
        val text = eg.rafeeq.app.datapacks.DataPacks.readInstalledText(context, "services")
            ?: eg.rafeeq.app.datapacks.DataPacks.readText(context, "services")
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
                        // The data's state names are not the screen's: the reviewed catalogue writes
                        // «notPublished» (camelCase) and «undated», while FeeLine draws «not_published» and
                        // «undated». Without this mapping a row with no price drew its label and nothing else -
                        // the «الرسوم مش منشورة» line simply vanished for 54 rows across the catalogue
                        // (measured on the final papers patch, 23 Dec).
                        val state = when (val raw = fee.optString("state", "missing")) {
                            "notPublished", "not_published" -> "not_published"
                            else -> raw
                        }
                        // "unconfirmed" values in the source are deliberately never rendered as prices.
                        val price = fee.optString("price").takeIf {
                            it.isNotBlank() && it != "غير مؤكد" && state != "unconfirmed"
                        }
                        add(ServiceFee(
                            latinDigits(fee.optString("label")), price?.let(::latinDigits), state,
                            fee.optString("sourceDate").takeIf { it.isNotBlank() }
                        ))
                    }
                }
                // Empty services (no steps and no documents) open as a blank page; hide until complete —
                // EXCEPT reference services: a tariff/digital reference has nothing to file by design,
                // and its page (online route, fees, note, explicit no-papers line) is the content.
                // Hiding those six dg-* references made them unreachable in native while web shows them.
                if (item.optString("noDocs") != "reference" &&
                    strings(item.optJSONArray("docs")).isEmpty() && strings(item.optJSONArray("steps")).isEmpty()) continue
                add(GovernmentService(
                    id = id, name = latinDigits(name), source = latinDigits(item.optString("source")),
                    sourceTitle = latinDigits(item.optString("sourceTitle")), sourceUrl = item.optString("sourceUrl"),
                    checkedAt = item.optString("checkedAt"), online = latinDigits(item.optString("online")),
                    office = latinDigits(item.optString("office")), documents = strings(item.optJSONArray("docs")),
                    steps = strings(item.optJSONArray("steps")), fees = fees, note = latinDigits(item.optString("note")),
                    sourceDate = item.optString("sourceDate").takeIf { it.isNotBlank() },
                    feesReadAt = item.optString("feesReadAt").takeIf { it.isNotBlank() },
                    phone = latinDigits(item.optString("phone").ifBlank { item.optString("hotline") }),
                    link = item.optString("link"),
                    noDocs = item.optString("noDocs"), noDocsLine = latinDigits(item.optString("noDocsLine")),
                    papers = papers(item.optJSONArray("papers")),
                    conditions = conditions(item.optJSONArray("conditions")),
                ))
            }
        }
    }.getOrDefault(emptyList())

    /** The papers with their details, in the order the data lists them. A paper with no name is dropped. */
    private fun papers(array: JSONArray?): List<ServicePaper> = buildList {
        if (array == null) return@buildList
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val name = latinDigits(o.optString("name")).takeIf { it.isNotBlank() } ?: continue
            add(
                ServicePaper(
                    name = name,
                    kind = o.optString("kind"),
                    whenText = o.optString("when").takeIf { it.isNotBlank() }?.let(::latinDigits),
                    what = latinDigits(o.optString("what")),
                    from = latinDigits(o.optString("from")),
                    how = latinDigits(o.optString("how")),
                    fee = o.optString("fee").takeIf { it.isNotBlank() }?.let(::latinDigits),
                    cases = strings(o.optJSONArray("cases")),
                    source = o.optString("source"),
                    readAt = o.optString("readAt"),
                )
            )
        }
    }

    /** The case conditions. A condition with no text is dropped rather than drawn as an empty row. */
    private fun conditions(array: JSONArray?): List<ServiceCondition> = buildList {
        if (array == null) return@buildList
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val text = latinDigits(o.optString("text")).takeIf { it.isNotBlank() } ?: continue
            add(ServiceCondition(kind = o.optString("kind"), text = text))
        }
    }

    private fun strings(array: JSONArray?): List<String> = buildList {
        if (array == null) return@buildList
        for (i in 0 until array.length()) {
            when (val v = array.opt(i)) {
                is String -> v.takeIf { it.isNotBlank() }?.let { add(latinDigits(it)) }
                is JSONObject -> {
                    // Docs with per-condition citations (id-card, birth-cert, criminal-record,
                    // marriage-doc, traffic-fines) are objects, not strings: optString() returns
                    // "" for them, which silently emptied the whole papers list for those
                    // services. Render "condition: text" so the condition survives.
                    val text = v.optString("text").takeIf { it.isNotBlank() } ?: continue
                    val cond = v.optString("if").takeIf { it.isNotBlank() }
                    add(latinDigits(if (cond != null) "$cond: $text" else text))
                }
                else -> Unit
            }
        }
    }
}
