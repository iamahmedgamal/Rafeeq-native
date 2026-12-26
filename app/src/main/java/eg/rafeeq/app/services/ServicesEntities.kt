package eg.rafeeq.app.services

import android.content.Context
import org.json.JSONArray
import eg.rafeeq.app.search.SearchIndex
import org.json.JSONObject

/**
 * The services map, v3 (22 Dec 2026): 51 entities over 12 sections, ordered the way the country uses them, not
 * the way the catalogue happens to be sorted.
 *
 * Ahmed's decision is the shape of the whole screen: «مش شرط كل حاجة تبقى فرع جوه حاجة. الفيش لوحده، شهادة
 * الميلاد لوحدها… في حاجات ليها كذا بند زي البطاقة وجواز السفر، وفي حاجات فردانية.» So 41 of the 51 are a
 * single card that opens its service, and the 10 that carry several procedures are the only ones that open a
 * page of their own.
 *
 * Every row here is bound to a `service_id` that already exists in the catalogue. Nothing is invented: the map
 * names services, it does not describe them.
 */
data class EntityAction(
    val label: String,
    val serviceId: String,
    val rowType: String,
    val note: String?,
)

data class EntityProcedure(
    val name: String,
    val serviceIds: List<String>,
    val rowType: String,
    val note: String?,
) {
    val firstServiceId: String? get() = serviceIds.firstOrNull()
}

data class ServiceEntity(
    val id: String,
    val name: String,
    val aliases: List<String>,
    val section: String,
    val order: Int,
    /** True for the 10 that open a page of procedures; false for the 41 that are a card of choices. */
    val opens: Boolean,
    val cardOptions: List<EntityAction>,
    val procedures: List<EntityProcedure>,
    val secondaryButtons: List<EntityAction>,
) {
    /** The number on the card's badge: how many choices the card carries.
     *  The badge itself is gone (Muse, 24 Dec), so nothing reads this today. It stays because it is the one
     *  place that answers «how many choices is this card» and the choice-count work in P1 will ask again;
     *  deleting it would only mean writing the same expression twice more. */
    val choices: Int get() = if (opens) procedures.size else cardOptions.size

    /** Where a tap on the card goes: its first procedure, or its first choice. */
    val firstServiceId: String?
        get() = if (opens) procedures.firstOrNull()?.firstServiceId else cardOptions.firstOrNull()?.serviceId

    /**
     * The card's one description line: the choices themselves, never an invented sentence about the service.
     *
     * One choice whose label is the entity's own name is not a description (main, 22 Dec, list item 5): the card
     * read «التأمين الصحي الشامل» over «التسجيل في التأمين الصحي الشامل», the title said twice. A single choice
     * that carries the name adds nothing, so the line is dropped and the card shows the title and its badge alone -
     * an empty line is better than a tautology. Two or more choices always show, because then the line is the list.
     */
    val summary: String
        get() {
            val parts = summaryParts
            if (parts.isEmpty()) return ""
            return parts.joinToString(" · ")
        }

    /**
     * The same line as [summary], as the choices it is made of, so the card can drop a whole choice that does not
     * fit instead of cutting one in half (main, 22 Dec, list item 5: «بطاقة التموين» read «فصل نفسي · ن.»).
     */
    val summaryParts: List<String>
        get() {
            val parts = if (opens) procedures.map { it.name } else cardOptions.map { it.label }
            if (parts.size == 1 && parts[0].contains(name.trim())) return emptyList()
            return parts
        }

    /** Search covers the name and every way people actually type it. */
    fun matches(needle: String): Boolean {
        val n = SearchIndex.norm(needle)
        if (n.isBlank()) return false
        return SearchIndex.norm(name).contains(n) || aliases.any { SearchIndex.norm(it).contains(n) }
    }
}

object ServicesEntities {

    private const val ASSET = "data/services-entities-v3.json"

    @Volatile private var cache: List<ServiceEntity>? = null

    fun load(context: Context): List<ServiceEntity> {
        cache?.let { return it }
        val parsed = runCatching {
            val text = context.assets.open(ASSET).bufferedReader().use { it.readText() }
            parse(text)
        }.getOrDefault(emptyList())
        cache = parsed
        return parsed
    }

    /** Pure, so a JVM test can hold the whole map without an AssetManager. */
    fun parse(text: String): List<ServiceEntity> {
        val root = JSONObject(text)
        val arr = root.optJSONArray("entities") ?: JSONArray()
        val out = ArrayList<ServiceEntity>(arr.length())
        for (i in 0 until arr.length()) {
            val e = arr.getJSONObject(i)
            if (!e.optBoolean("publish", true)) continue
            val options = ArrayList<EntityAction>()
            e.optJSONArray("card_options")?.let { list ->
                for (j in 0 until list.length()) {
                    val o = list.getJSONObject(j)
                    options += EntityAction(
                        label = o.optString("label"),
                        serviceId = o.optString("service_id"),
                        rowType = o.optString("row_type"),
                        note = o.optString("note").takeIf { it.isNotBlank() },
                    )
                }
            }
            val procedures = ArrayList<EntityProcedure>()
            e.optJSONArray("procedures")?.let { list ->
                for (j in 0 until list.length()) {
                    val p = list.getJSONObject(j)
                    val ids = ArrayList<String>()
                    p.optJSONArray("service_ids")?.let { s -> for (k in 0 until s.length()) ids += s.getString(k) }
                    procedures += EntityProcedure(
                        name = p.optString("name"),
                        serviceIds = ids,
                        rowType = p.optString("row_type"),
                        note = p.optString("note").takeIf { it.isNotBlank() },
                    )
                }
            }
            val secondary = ArrayList<EntityAction>()
            e.optJSONArray("secondary_buttons")?.let { list ->
                for (j in 0 until list.length()) {
                    val b = list.getJSONObject(j)
                    secondary += EntityAction(
                        label = b.optString("label"),
                        serviceId = b.optString("service_id"),
                        rowType = b.optString("row_type"),
                        note = b.optString("note").takeIf { it.isNotBlank() },
                    )
                }
            }
            val aliases = ArrayList<String>()
            e.optJSONArray("also_searched_as")?.let { a -> for (j in 0 until a.length()) aliases += a.getString(j) }
            out += ServiceEntity(
                id = e.optString("entity_id"),
                name = e.optString("name_ar"),
                aliases = aliases,
                section = e.optString("section"),
                order = e.optInt("order", i + 1),
                opens = e.optBoolean("opens", false),
                cardOptions = options,
                procedures = procedures,
                secondaryButtons = secondary,
            )
        }
        return out.sortedBy { it.order }
    }

    /**
     * The 12 sections in usage order. A section's place is its first entity's `order`, so the list is the map's
     * own order and not an alphabet.
     */
    fun sections(entities: List<ServiceEntity>): List<Pair<String, List<ServiceEntity>>> =
        entities.sortedBy { it.order }
            .groupBy { it.section }
            .entries
            .sortedBy { (_, list) -> list.minOf { it.order } }
            .map { it.key to it.value }

    fun byId(entities: List<ServiceEntity>, id: String?): ServiceEntity? =
        id?.let { wanted -> entities.firstOrNull { it.id == wanted } }
}
