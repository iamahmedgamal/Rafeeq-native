package eg.rafeeq.app.config

import org.json.JSONObject

/**
 * Remote-control contract (Ahmed: the dashboard controls literally everything,
 * no app update for a section toggle, a points value, or a catalog price).
 *
 * Delivery follows Ahmed's data direction: this config is a versioned data
 * pack (`remote-config`) on the small manifest — base behaviour ships in the
 * APK, a dashboard publish downloads as a diff, and no screen open ever reads
 * Firebase. The bundled defaults below ARE current behaviour, so an absent,
 * stale, or invalid pack changes nothing. The server stays the authority for
 * balances and redeem; points/catalog here are the dashboard-published rules
 * and display catalog the app reads offline.
 *
 * Pack shape (schemaVersion 1), published by the dashboard:
 * {
 *   "schemaVersion": 1,
 *   "sections": { "<id>": {"enabled": false, "state": "maintenance",
 *                          "maintenance": "…", "title": "…"} },
 *   "points":   { "bestAnswer": 15, "usefulPost": 10, "radarApproved": 25,
 *                 "qualifiedLike": 1, "correctReport": 10, "transitLine": 10,
 *                 "referralInviter": 15, "referralInvitee": 5, "dailyCap": 10 },
 *   "catalog":  [ {"id": "…", "kind": "…", "target": "…", "title": "…",
 *                  "titleEn": "…", "days": 90, "cost": 30, "minXp": 0,
 *                  "visible": true} ],
 *   "cards":    [ {"id": "…", "hidden": false, "state": "active",
 *                  "title": "…", "description": "…"} ]
 * }
 * `cards` is the legacy live-control array (config/LiveConfig.kt): its order
 * IS the dashboard's home-card order, applied by applyLiveCards() in
 * HomeModel.groups(). It was parsed nowhere and groups() was called without
 * live=, so a dashboard reorder never reached the home screen (item 21).
 * Unknown section ids are dropped, out-of-range numbers reject the whole
 * pack, and the always-visible sections below can never be switched off —
 * a bad publish must fail closed to bundled behaviour, never trap the user.
 */

/** Dashboard's nine toggles mapped to native ids, plus every other lane id. */
val REMOTE_SECTION_IDS = listOf(
    "home", "worship", "transit", "services", "abroad", "goals",
    "community", "profile",
    "expenses", "bills", "vault", "products", "schools", "offices",
    "emergency", "cards", "inbox", "ask", "suggest",
)

/** Legacy live-control rule kept: these never hide. Home/profile added —
 *  disabling either traps the user with no way back. */
// «دليل المنتجات» is in this set (main, 27 Dec 2026): Ahmed named it one of the sections that must never be
// hidden, and a dashboard row with enabled:false took it off Home in 541 - the audit's whole-home dump had no
// products card under any name. A flag that can remove it is a flag that can remove the section he asked for.
val REMOTE_ALWAYS_ENABLED = setOf("home", "profile", "emergency", "services", "worship", "products")

/**
 * What the shell should do with a tab id (main, 28 Dec 2026).
 *
 * The distinction is the whole point: a section the team paused **on purpose, in words it wrote**, is a message to
 * the person. An id that is not a section at all - a home tile's target, a route nobody registered, a name that was
 * removed - is not a pause, and the app must never tell someone the team stopped something nobody stopped.
 */
enum class SectionGate { OPEN, PAUSED_BY_TEAM, UNKNOWN }

data class RemoteSection(
    val enabled: Boolean = true,
    /** "active" | "maintenance" | "hidden" (legacy live-control states). */
    val state: String = "active",
    val maintenance: String = "",
    val title: String = "",
    val titleEn: String = "",
    val maintenanceEn: String = "",
)

data class PointsRules(
    val bestAnswer: Int = 15,
    val usefulPost: Int = 10,
    val radarApproved: Int = 25,
    val qualifiedLike: Int = 1,
    val correctReport: Int = 10,
    val transitLine: Int = 10,
    val referralInviter: Int = 15,
    val referralInvitee: Int = 5,
    val dailyCap: Int = 10,
)

data class CatalogItem(
    val id: String, val kind: String, val target: String,
    val title: String, val titleEn: String,
    val days: Int, val cost: Int, val minXp: Int, val visible: Boolean = true,
)

data class RemoteConfig(
    val sections: Map<String, RemoteSection> = emptyMap(),
    val points: PointsRules = PointsRules(),
    /** Dashboard-published display catalog; empty bundled = server store only. */
    val catalog: List<CatalogItem> = emptyList(),
    /** Dashboard home-card order/titles from the pack's `cards` array; null = no dashboard order published. */
    val live: LiveConfig? = null,
) {
    fun section(id: String): RemoteSection = sections[id] ?: RemoteSection()

    /** Gate decision. Unknown/removed section ids (including family) stay off. */
    fun isEnabled(id: String, healthFeatures: Boolean = false): Boolean {
        if (id !in REMOTE_SECTION_IDS) return false
        if (id in REMOTE_ALWAYS_ENABLED) return true
        val s = section(id)
        return s.enabled && s.state != "hidden" && s.state != "maintenance"
    }

    /**
     * The shell's decision for a tab id. [SectionGate.PAUSED_BY_TEAM] is only ever returned when the dashboard
     * carried its own maintenance words: the sentence «القسم ده متوقف مؤقتاً من الإدارة» reaches a person only
     * when a person wrote it, and there is no other path that produces it.
     */
    fun gate(id: String, healthFeatures: Boolean = false): SectionGate {
        if (isEnabled(id, healthFeatures)) return SectionGate.OPEN
        if (id !in REMOTE_SECTION_IDS) return SectionGate.UNKNOWN
        val s = section(id)
        val authored = s.maintenance.isNotBlank() || s.maintenanceEn.isNotBlank() ||
            s.title.isNotBlank() || s.titleEn.isNotBlank()
        return if (authored) SectionGate.PAUSED_BY_TEAM else SectionGate.UNKNOWN
    }

    fun disabledIds(healthFeatures: Boolean = false): Set<String> =
        REMOTE_SECTION_IDS.filter { !isEnabled(it, healthFeatures) }.toSet()

    /** Title overrides for home tiles (blank ignored downstream). */
    fun labels(en: Boolean = false): Map<String, String> =
        sections.mapValues { if (en) it.value.titleEn else it.value.title }.filterValues { it.isNotBlank() }

    fun visibleCatalog(): List<CatalogItem> = catalog.filter { it.visible }

    companion object { val BUNDLED = RemoteConfig() }
}

private fun JSONObject.boundedText(key: String, limit: Int): String =
    (opt(key) as? String)?.trim()?.take(limit) ?: ""

/** Parse + validate a published pack. Null = reject whole pack, keep bundled/last-good. */
fun remoteConfig(raw: JSONObject?): RemoteConfig? {
    if (raw == null || raw.optInt("schemaVersion", -1) != 1) return null

    val sections = mutableMapOf<String, RemoteSection>()
    val sectionsJson = raw.optJSONObject("sections")
    if (sectionsJson != null) {
        val keys = sectionsJson.keys()
        while (keys.hasNext()) {
            val id = keys.next()
            if (id !in REMOTE_SECTION_IDS) continue
            val row = sectionsJson.optJSONObject(id) ?: return null
            val state = (row.opt("state") as? String) ?: "active"
            if (state !in LIVE_STATES) return null
            val enabled = if (row.has("enabled")) row.optBoolean("enabled", true) else state == "active"
            sections[id] = RemoteSection(
                enabled = enabled || id in REMOTE_ALWAYS_ENABLED,
                state = if (id in REMOTE_ALWAYS_ENABLED) "active" else state,
                maintenance = row.boundedText("maintenance", 180),
                // A retired name must not come back through a section title (review, 8.2): labels() blocked it
                // for cards and the dashboard title path did not, so an old publish like «ورقك ومصالحك» returned
                // as a Home tile name.
                title = row.boundedText("title", 65).takeUnless { it.isBannedLabel() } ?: "",
                titleEn = row.boundedText("titleEn", 65).takeUnless { it.isBannedLabel() } ?: "",
                maintenanceEn = row.boundedText("maintenanceEn", 180),
            )
        }
    }

    val pointsJson = raw.optJSONObject("points")
    fun pointsField(key: String, fallback: Int): Int? {
        if (pointsJson == null || !pointsJson.has(key)) return fallback
        val v = pointsJson.optInt(key, -1)
        return if (v in 0..10_000) v else null
    }
    val defaults = PointsRules()
    val points = PointsRules(
        bestAnswer = pointsField("bestAnswer", defaults.bestAnswer) ?: return null,
        usefulPost = pointsField("usefulPost", defaults.usefulPost) ?: return null,
        radarApproved = pointsField("radarApproved", defaults.radarApproved) ?: return null,
        qualifiedLike = pointsField("qualifiedLike", defaults.qualifiedLike) ?: return null,
        correctReport = pointsField("correctReport", defaults.correctReport) ?: return null,
        transitLine = pointsField("transitLine", defaults.transitLine) ?: return null,
        referralInviter = pointsField("referralInviter", defaults.referralInviter) ?: return null,
        referralInvitee = pointsField("referralInvitee", defaults.referralInvitee) ?: return null,
        dailyCap = pointsField("dailyCap", defaults.dailyCap) ?: return null,
    )

    val catalog = mutableListOf<CatalogItem>()
    val catalogJson = raw.optJSONArray("catalog")
    if (catalogJson != null) {
        if (catalogJson.length() > 200) return null
        val seen = HashSet<String>()
        for (i in 0 until catalogJson.length()) {
            val row = catalogJson.optJSONObject(i) ?: return null
            val id = row.optString("id").trim()
            val cost = row.optInt("cost", -1)
            val days = row.optInt("days", -1)
            val minXp = row.optInt("minXp", 0)
            if (id.isEmpty() || !seen.add(id)) return null
            if (cost !in 0..1_000_000 || days !in 0..3_650 || minXp !in 0..1_000_000) return null
            catalog += CatalogItem(
                id = id,
                kind = row.boundedText("kind", 40),
                target = row.boundedText("target", 80),
                title = row.boundedText("title", 80),
                titleEn = row.boundedText("titleEn", 80),
                days = days, cost = cost, minXp = minXp,
                visible = row.optBoolean("visible", true),
            )
        }
    }

    // The dashboard's home-card order rides the same pack as the legacy
    // live-control `cards` array; liveConfiguration() already validates it
    // (unknown/duplicate ids dropped, always-visible sections unhideable).
    // Absent or empty = no dashboard order, bundled behaviour stands.
    // A banner with no card order is still a publish (review, 8.3): takeIf on the card list alone dropped the
    // whole LiveConfig, so an announcement published without a card order never showed.
    val live = liveConfiguration(raw)?.takeIf { it.cards.isNotEmpty() || it.banner.text.isNotBlank() || it.banner.textEn.isNotBlank() }

    return RemoteConfig(sections, points, catalog, live)
}
