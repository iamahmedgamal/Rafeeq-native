package eg.rafeeq.app.profile

import eg.rafeeq.app.storage.KeyValueStore
import org.json.JSONObject

data class QuietHours(val enabled: Boolean? = true, val from: String? = "23:00", val to: String? = "06:30") {
    fun toJson() = JSONObject().also { j -> enabled?.let { j.put("enabled", it) }; from?.let { j.put("from", it) }; to?.let { j.put("to", it) } }
}

data class AdvicePolicy(
    val enabled: Boolean, val maxPerDay: Int, val updateNotice: Boolean, val quiet: QuietHours,
    val categoryDefaults: Map<String, String>, val updateText: String,
)

/** The signed-in person's notification choices. `smart` is keyed by ADVICE_CATS. */
data class NotifPrefs(
    val prayers: Map<String, String>, val adhanStyle: String, val muezzin: String, val appTone: String, val vibration: Boolean,
    val fasting: Boolean, val family: Boolean, val general: Boolean, val renewalReminders: Boolean, val quietHours: QuietHours,
    val smart: Map<String, String>,
) {
    fun toJson(): JSONObject = JSONObject().also { j ->
        j.put("prayers", JSONObject(prayers)); j.put("adhanStyle", adhanStyle); j.put("muezzin", muezzin); j.put("appTone", appTone)
        j.put("vibration", vibration); j.put("fasting", fasting); j.put("family", family); j.put("general", general)
        j.put("renewalReminders", renewalReminders); j.put("quietHours", quietHours.toJson()); smart.forEach { (k, v) -> j.put(k, v) }
    }
}

/** Port of the preference half of utils/notificationPrefs.js (defaults, advice policy, migration, getNotifPrefs/saveNotifPrefs). Scheduling and audio are not here. */
object NotifPrefsStore {
    const val KEY = "rfq_notif_prefs"
    const val REMOTE_AUDIO_KEY = "rfq_remote_audio_cfg"
    const val MIGRATION_KEY = "rfq_notif_migrated_v2_10"
    /** The five keys live in [eg.rafeeq.app.worship.Prayers]; this name stays for the callers that use it. */
    val PRAYER_KEYS = eg.rafeeq.app.worship.Prayers.KEYS
    val ADVICE_CATS = listOf("smartAdhkar", "smartFasting", "smartServices", "smartFamily", "smartGeneral")
    private val ADVICE_CAT_DEFAULTS = mapOf("smartAdhkar" to "silent", "smartFasting" to "silent", "smartServices" to "off", "smartFamily" to "off", "smartGeneral" to "off")
    val APP_TONE_IDS = listOf("tone1", "tone2", "tone3", "tone4", "tone5", "tone6", "default")
    private val HHMM = Regex("^([01]\\d|2[0-3]):[0-5]\\d$")
    private val STATES = setOf("sound", "silent", "off")
    /**
     * The five prayers notify from the first launch with **the app's own voice announcement for that prayer**
     * (`prayer_fajr.mp3` … `prayer_isha.mp3`, «حان الآن موعد أذان الفجر»), not the phone's default tone and not
     * silence (main, 20 Dec, from Ahmed's own words). A recording (`ahmed_al_imadi` …) is a choice the person makes;
     * `AdhanChoice()` starts with none.
     */
    val DEFAULT_PRAYERS = PRAYER_KEYS.associateWith { "adhan" }

    private fun truthy(v: Any?) = when (v) { null, JSONObject.NULL -> false; is Boolean -> v; is Number -> v.toDouble() != 0.0 && !v.toDouble().isNaN(); is String -> v.isNotEmpty(); else -> true }
    private fun str(j: JSONObject?, k: String): String? = (j?.opt(k) as? String)

    fun remoteAudioConfig(s: KeyValueStore): JSONObject = try { JSONObject(s.get(REMOTE_AUDIO_KEY) ?: "{}") } catch (e: Exception) { JSONObject() }

    fun sanitizeAdvicePolicy(raw: JSONObject?): AdvicePolicy {
        val nRaw = raw?.opt("maxPerDay")
        val n = when (nRaw) { is Number -> nRaw.toDouble(); is String -> nRaw.trim().let { if (it.isEmpty()) 0.0 else it.toDoubleOrNull() ?: Double.NaN }; is Boolean -> if (nRaw) 1.0 else 0.0; null, JSONObject.NULL -> Double.NaN; else -> Double.NaN }
        val q = raw?.opt("quiet") as? JSONObject
        val cd = raw?.opt("categoryDefaults") as? JSONObject
        val cats = ADVICE_CATS.associateWith { c -> str(cd, c)?.takeIf { it in STATES } ?: ADVICE_CAT_DEFAULTS.getValue(c) }
        val ut = (raw?.opt("updateText") as? String)?.replace(Regex("[\\u0000-\\u001f\\u007f<>]"), " ")?.replace(Regex("\\s+"), " ")?.trim()?.take(100) ?: ""
        // An absent maxPerDay is the default (3), not zero (main, 24 Dec): it read as 0.0, passed the range check
        // and turned every advice off for anyone whose remote config simply did not name the field.
        return AdvicePolicy(
            enabled = raw?.opt("enabled") != false,
            maxPerDay = if (n == Math.floor(n) && n >= 0 && n <= 5) n.toInt() else 3,
            updateNotice = raw?.opt("updateNotice") != false,
            quiet = QuietHours(q?.opt("enabled") != false, (str(q, "from") ?: "").let { if (HHMM.matches(it)) it else "23:00" }, (str(q, "to") ?: "").let { if (HHMM.matches(it)) it else "06:30" }),
            categoryDefaults = cats, updateText = ut,
        )
    }
    fun advicePolicy(s: KeyValueStore) = sanitizeAdvicePolicy(remoteAudioConfig(s).opt("advicePolicy") as? JSONObject)

    private fun quietFrom(o: Any?, fallback: QuietHours): QuietHours =
        (o as? JSONObject)?.let { QuietHours(if (it.has("enabled")) (it.opt("enabled") as? Boolean ?: truthy(it.opt("enabled"))) else null, str(it, "from"), str(it, "to")) } ?: fallback

    fun get(s: KeyValueStore): NotifPrefs {
        val remote = remoteAudioConfig(s)
        val defStyle = if (remote.opt("defaultPrayerStyle") == "silent") "silent" else "voice"
        val defTone = (remote.opt("defaultAppTone") as? String)?.takeIf { it in APP_TONE_IDS } ?: "tone1"
        val pol = advicePolicy(s)
        fun defaults(): NotifPrefs = NotifPrefs(DEFAULT_PRAYERS, defStyle, "cairo_abdulbasit", defTone, true, true, true, true, false, pol.quiet, pol.categoryDefaults)
        return try {
            val raw = s.get(KEY) ?: return defaults()
            var p = JSONObject(raw)
            if (s.get(MIGRATION_KEY) == null) {
                s.set(MIGRATION_KEY, "1")
                val keep = p.opt("quietHours")
                p = JSONObject(p.toString()).also { j ->
                    j.put("smartFamily", "off"); j.put("smartServices", "off"); j.put("smartGeneral", "off")
                    j.put("quietHours", if (truthy(keep)) keep else QuietHours().toJson())
                }
                s.set(KEY, p.toString())
            }
            val prayers = HashMap(DEFAULT_PRAYERS)
            (p.opt("prayers") as? JSONObject)?.let { pj -> pj.keys().forEach { k -> (pj.opt(k) as? String)?.let { v -> prayers[k] = v } } }
            fun state(k: String, fb: String) = str(p, k)?.takeIf { it in STATES } ?: fb
            fun flag(k: String, fb: Boolean) = if (p.has(k)) truthy(p.opt(k)) else fb
            NotifPrefs(
                prayers = prayers, adhanStyle = if (p.opt("adhanStyle") == "silent") "silent" else "voice",
                muezzin = (p.opt("muezzin") as? String)?.takeIf { it.isNotEmpty() } ?: "cairo_abdulbasit",
                appTone = (p.opt("appTone") as? String)?.takeIf { it in APP_TONE_IDS } ?: defTone,
                vibration = flag("vibration", true), fasting = flag("fasting", true), family = flag("family", true), general = flag("general", true),
                renewalReminders = p.opt("renewalReminders") == true, quietHours = quietFrom(p.opt("quietHours"), pol.quiet),
                smart = mapOf(
                    "smartAdhkar" to state("smartAdhkar", pol.categoryDefaults.getValue("smartAdhkar")),
                    "smartFasting" to state("smartFasting", if (p.opt("fasting") == false) "off" else pol.categoryDefaults.getValue("smartFasting")),
                    "smartFamily" to state("smartFamily", pol.categoryDefaults.getValue("smartFamily")),
                    "smartServices" to state("smartServices", pol.categoryDefaults.getValue("smartServices")),
                    "smartGeneral" to state("smartGeneral", pol.categoryDefaults.getValue("smartGeneral")),
                ),
            )
        } catch (e: org.json.JSONException) {
            NotifPrefs(DEFAULT_PRAYERS, defStyle, "cairo_abdulbasit", defTone, true, true, true, true, false, QuietHours(), ADVICE_CAT_DEFAULTS_OFF)
        }
    }
    // the catch branch of getNotifPrefs spreads DEFAULT_NOTIF_PREFS (not the policy)
    private val ADVICE_CAT_DEFAULTS_OFF = mapOf("smartAdhkar" to "silent", "smartFasting" to "silent", "smartFamily" to "off", "smartServices" to "off", "smartGeneral" to "off")

    fun save(s: KeyValueStore, prefs: NotifPrefs) { s.set(KEY, prefs.toJson().toString()) }
}

/* Patch helpers matching the notification sheet's onClick merges in App.jsx 643-730. */
fun NotifPrefs.withPrayer(key: String, mode: String) = copy(prayers = prayers + (key to mode))
fun NotifPrefs.withAllPrayersOff() = copy(prayers = NotifPrefsStore.PRAYER_KEYS.associateWith { "off" })

/** The other half of the same control: every prayer back to its audible default. */
fun NotifPrefs.withAllPrayersOn() = copy(prayers = NotifPrefsStore.PRAYER_KEYS.associateWith { "adhan" })

/** True while any prayer would actually make a sound, which is what the one-tap control acts on. */
fun NotifPrefs.anyPrayerAudible() = NotifPrefsStore.PRAYER_KEYS.any { (prayers[it] ?: "adhan") != "off" }
/** Choosing a state for the fasting advice also turns the fasting reminder flag on unless it is off. */
fun NotifPrefs.withSmart(key: String, mode: String) = copy(
    smart = smart + (key to mode),
    fasting = if (key == "smartFasting") mode != "off" else fasting,
)
fun NotifPrefs.withQuietEnabled(on: Boolean) = copy(quietHours = quietHours.copy(enabled = on))
fun NotifPrefs.withQuietTime(from: String? = null, to: String? = null) =
    copy(quietHours = quietHours.copy(enabled = true, from = from ?: quietHours.from, to = to ?: quietHours.to))
fun NotifPrefs.withReminderToggles(on: Boolean) = copy(family = on, general = on)
