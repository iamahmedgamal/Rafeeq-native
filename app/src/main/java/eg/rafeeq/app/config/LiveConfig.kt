package eg.rafeeq.app.config

import org.json.JSONObject

/** Port of utils/liveControl.js. Source of truth is the Firestore doc settings/<kind>, cached on device (legacy: localStorage rfq_config_*; one-shot reads, 6h TTL). */
val LIVE_CARD_IDS = listOf("community","services","transit","vault","worship","bills","schools","abroad","emergency","goals","products","cards","expenses")
val LIVE_SECTION_IDS = LIVE_CARD_IDS + listOf("inbox","profile","suggest","ask")
val LIVE_STATES = listOf("active","maintenance","hidden")
// A card the app cannot lose (review, 8.1): REMOTE_ALWAYS_ENABLED already treats profile as unhideable, and the
// guard only covered the `hidden` flag - a publish with state:"hidden" on emergency, services or worship passed
// validation and took the card off Home for every user, which the pack contract forbids.
private val ALWAYS_VISIBLE = setOf("emergency","services","worship","profile","products")

data class LiveCardRow(
    val id: String, val hidden: Boolean, val state: String?, val maintenance: String, val maintenanceEn: String,
    val title: String, val titleEn: String, val description: String, val descriptionEn: String,
)
data class LiveBanner(val showOnSite: Boolean, val text: String, val textEn: String, val target: String)
data class LiveConfig(val cards: List<LiveCardRow>, val banner: LiveBanner)

private fun JSONObject.text(k: String, limit: Int) = (opt(k) as? String)?.trim()?.take(limit) ?: ""

/** Ahmed 2026-12-17: one calm name per family; a dashboard title saved before the unification must not resurrect a retired label. */
val BANNED_LABELS = setOf("بدّل منتجك", "دليل المنتجات والمقاطعة", "مقاطعة المنتجات", "دليل المنتجات والبدائل", "ورقك ومصالحك", "ورقك والمصالح")
fun String?.isBannedLabel() = this?.trim() in BANNED_LABELS
private fun JSONObject.label(k: String, limit: Int) = text(k, limit).takeUnless { it.isBannedLabel() } ?: ""

fun liveConfiguration(raw: JSONObject?): LiveConfig? {
    if (raw == null || raw.optInt("schemaVersion", -1) != 1) return null
    val cards = mutableListOf<LiveCardRow>(); val used = HashSet<String>()
    val arr = raw.optJSONArray("cards")
    for (i in 0 until (arr?.length() ?: 0)) {
        val row = arr!!.optJSONObject(i) ?: continue
        val id = row.optString("id")
        if (id !in LIVE_SECTION_IDS || !used.add(id)) continue
        // State is guarded as well as hidden (review, 8.1): a locked id falls back to the guarded hidden path, so
        // neither "state":"hidden" nor "state":"maintenance" can reach a card the app must always show.
        val st = (row.opt("state") as? String)?.takeIf { id !in ALWAYS_VISIBLE }
        val state = if (st in LIVE_STATES) st else null
        cards += LiveCardRow(
            id, row.optBoolean("hidden", false) && id !in ALWAYS_VISIBLE, state,
            if (state != null) row.text("maintenance", 180) else "", if (state != null) row.text("maintenanceEn", 180) else "",
            row.label("title", 65), row.label("titleEn", 65), row.text("description", 140), row.text("descriptionEn", 140)
        )
    }
    val b = raw.optJSONObject("banner")
    val target = b?.optString("target").orEmpty()
    val targetOk = target in LIVE_CARD_IDS && cards.none { it.id == target && (if (it.state != null) it.state == "hidden" else it.hidden) }
    return LiveConfig(cards, LiveBanner(b?.optBoolean("showOnSite", false) == true, b.textOrEmpty("text", 180), b.textOrEmpty("textEn", 180), if (targetOk) target else ""))
}
private fun JSONObject?.textOrEmpty(k: String, l: Int) = this?.text(k, l) ?: ""

/** Result of liveSection(): state defaults to "active". */
data class LiveSection(val state: String, val title: String?, val message: String?)
fun liveSection(cfg: LiveConfig?, id: String, en: Boolean = false): LiveSection {
    val row = cfg?.cards?.firstOrNull { it.id == id }
    val st = if (row?.state in LIVE_STATES) row!!.state!! else "active"
    return LiveSection(st, if (en) row?.titleEn else row?.title, if (en) row?.maintenanceEn else row?.maintenance)
}

/** Cards after applyLiveCards(): override order first (hidden removed), then the rest in base order. liveTitle/liveDescription carried separately. */
data class LiveCard<T>(val card: T, val liveTitle: String?, val liveDescription: String?)
fun <T> applyLiveCards(cards: List<T>, id: (T) -> String, cfg: LiveConfig?, en: Boolean): List<LiveCard<T>> {
    val map = LinkedHashMap(cards.associateBy(id))
    val out = mutableListOf<LiveCard<T>>()
    for (o in cfg?.cards.orEmpty()) {
        val base = map.remove(o.id) ?: continue
        val visible = if (o.state != null) o.state != "hidden" else !o.hidden
        if (visible) out += LiveCard(base, if (en) o.titleEn else o.title, if (en) o.descriptionEn else o.description)
    }
    return out + map.values.map { LiveCard(it, null, null) }
}

/** Effective Arabic home-card title, legacy cardTitle(): liveTitle || remote label (remoteCfg.labels[id], trimmed) || i18n card_<id>_t || fallback. */
fun effectiveTitle(live: String?, remoteLabel: String?, i18n: String?, fallback: String) =
    live?.takeIf { it.isNotEmpty() } ?: remoteLabel?.trim()?.takeIf { it.isNotEmpty() } ?: i18n ?: fallback
