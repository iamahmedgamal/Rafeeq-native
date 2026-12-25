package eg.rafeeq.app.config

import org.json.JSONArray
import org.json.JSONObject

/** Current public API envelope, not the unpublished remote-config pack schema. */
object LiveControlBridge {
    const val PATH = "/api/account?action=live_control"
    const val SUCCESS_TTL_MS = 15L * 60 * 1000
    const val FAILURE_BACKOFF_MS = 2L * 60 * 1000

    fun shouldFetch(now: Long, lastSuccess: Long, lastAttempt: Long): Boolean {
        fun recently(at: Long, interval: Long) = at > 0L && at <= now && now - at < interval
        return !recently(lastSuccess, SUCCESS_TTL_MS) && !recently(lastAttempt, FAILURE_BACKOFF_MS)
    }

    /** Invalid/missing envelope must not look like an owner's explicit empty withdrawal list. */
    fun parse(raw: JSONObject?): LiveConfig? {
        if (raw?.optInt("schemaVersion", -1) != 1) return null
        val config = raw.optJSONObject("config") ?: return null
        if (config.optInt("schemaVersion", -1) != 1 || config.optJSONObject("banner") == null) return null
        val cards = config.optJSONArray("cards") ?: return null
        if (cards.length() > LIVE_SECTION_IDS.size) return null
        val ids = mutableSetOf<String>()
        for (i in 0 until cards.length()) {
            val row = cards.optJSONObject(i) ?: return null
            val id = row.optString("id")
            if (id !in LIVE_SECTION_IDS || !ids.add(id)) return null
            if (row.has("state") && row.optString("state") !in LIVE_STATES) return null
        }
        return liveConfiguration(config)
    }

    /** Persist only the validated public presentation fields, never provenance/contact metadata. */
    fun cachePayload(config: LiveConfig): String {
        val rows = JSONArray()
        for (card in config.cards) rows.put(JSONObject().apply {
            put("id", card.id); put("hidden", card.hidden)
            if (card.state != null) put("state", card.state)
            put("title", card.title); put("titleEn", card.titleEn)
            put("description", card.description); put("descriptionEn", card.descriptionEn)
            put("maintenance", card.maintenance); put("maintenanceEn", card.maintenanceEn)
        })
        val banner = JSONObject().apply {
            put("showOnSite", config.banner.showOnSite)
            put("text", config.banner.text); put("textEn", config.banner.textEn); put("target", config.banner.target)
        }
        return JSONObject().put("schemaVersion", 1).put("config", JSONObject()
            .put("schemaVersion", 1).put("cards", rows).put("banner", banner)).toString()
    }

    /** Explicit live states gate routes; legacy hidden only hides the home card, as in the web client.
     * Protected home/profile/services/worship/emergency always stay available and invalid/removed IDs never return. */
    fun merge(base: RemoteConfig, live: LiveConfig): RemoteConfig {
        val sections = base.sections.toMutableMap()
        for (row in live.cards) {
            val prior = base.section(row.id)
            val state = row.state
            if (row.id !in REMOTE_ALWAYS_ENABLED && state != null) {
                sections[row.id] = prior.copy(enabled = state == "active", state = state,
                    maintenance = row.maintenance, maintenanceEn = row.maintenanceEn)
            }
        }
        return base.copy(sections = sections, live = live)
    }

    /** The now-app-only banner is shown by its localized text, not the retired showOnSite switch. */
    fun banner(live: LiveConfig?, en: Boolean): LiveBanner? = live?.banner?.let {
        val text = if (en) it.textEn else it.text
        if (text.isBlank()) null else it.copy(text = text)
    }
}
