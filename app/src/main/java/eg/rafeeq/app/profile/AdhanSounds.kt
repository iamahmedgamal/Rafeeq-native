package eg.rafeeq.app.profile

import eg.rafeeq.app.storage.KeyValueStore
import org.json.JSONObject

/**
 * Recorded adhan sounds, ported from `src/utils/notificationPrefs.js`
 * (ADHAN_SOUNDS, adhanSoundAppliesTo, adhanSoundForPrayer,
 * sanitizeAdhanChoice, adhanNativeFile) on branch `integration/dec10`
 * (head 709b194f, commit 37ab3776 "adhan widgets v3").
 *
 * The catalogue is three recordings:
 * - Ahmed Al-Imadi's adhan (178s, every prayer);
 * - Mishary Alafasy's adhan, Fajr only (183s);
 * - a dua after the adhan (23s, `afterOnly`: a dua is not a call to prayer,
 *   so it is offered after the adhan and never as the sound of one).
 *
 * The choice lives under its OWN key (`rfq_adhan_sound_v1`) on purpose:
 * this is the one notification setting that travels to the account, and
 * keeping it apart is what lets the sync carry the choice without carrying
 * the rest of the notification prefs.
 *
 * What this file does NOT do (needs a real checkout, not a snapshot push):
 * the 3 .ogg binaries (res/raw), the plan-based scheduler
 * (AdhanScheduler.java: fortnight of exact alarms, daily top-up, reboot
 * replan, 15-minute grace, RafeeqAudioService foreground service with a
 * stop action) and the manifest entries. Until those land, the picker below
 * offers only the rows whose recording is actually bundled (a recording
 * listed but not present in the build is NOT offered — the React rule, via
 * a HEAD probe there and a raw-resource lookup here), and the default stays
 * the app's own voice announcement: an adhan is opt-in, never switched on
 * by an update.
 */
object AdhanSounds {

    const val ADHAN_NONE = "none"

    /** The default recording, and Fajr's own (main, 19 Dec). */
    const val DEFAULT_SOUND = "ahmed_al_imadi"
    val DEFAULT_PER_PRAYER: Map<String, String> = mapOf("Fajr" to "mishary_afasy_fajr")

    /** The choice key — its own key on purpose (see the class doc). */
    const val ADHAN_CHOICE_KEY = "rfq_adhan_sound_v1"

    data class AdhanSound(
        val id: String,
        val label: String,
        val labelEn: String,
        /** Short name for the per-prayer picker segments ("العيمادي", "العفاسي — الفجر"). */
        val shortLabel: String,
        val file: String,
        val seconds: Int,
        /** "all" or the list of prayer keys this recording may sound for. */
        val prayers: List<String>,
        /** True for the dua: offered after the adhan, never as the sound of one. */
        val afterOnly: Boolean = false
    ) {
        /** The bundled resource name, without the extension (raw:ahmed_al_imadi). */
        val rawName: String get() = file.substringBeforeLast('.')
    }

    val SOUNDS: List<AdhanSound> = listOf(
        AdhanSound(
            id = "ahmed_al_imadi", label = "أذان أحمد العيمادي", labelEn = "Adhan — Ahmed Al-Imadi",
            shortLabel = "العيمادي",
            file = "ahmed_al_imadi.ogg", seconds = 178, prayers = eg.rafeeq.app.worship.Prayers.KEYS
        ),
        AdhanSound(
            id = "mishary_afasy_fajr", label = "أذان مشاري العفاسي — الفجر", labelEn = "Adhan — Mishary Alafasy (Fajr)",
            shortLabel = "العفاسي — الفجر",
            file = "mishary_afasy_fajr.ogg", seconds = 183, prayers = listOf("Fajr")
        ),
        AdhanSound(
            id = "dua_after_adhan", label = "دعاء بعد الأذان", labelEn = "Dua after the adhan",
            shortLabel = "الدعاء",
            file = "dua_after_adhan.ogg", seconds = 23,
            prayers = eg.rafeeq.app.worship.Prayers.KEYS, afterOnly = true
        )
    )

    fun soundById(id: String?): AdhanSound? = SOUNDS.find { it.id == id }

    /** Whether this recording may sound for one prayer (never for an after-only dua). */
    fun appliesTo(sound: AdhanSound?, prayerKey: String): Boolean {
        if (sound == null || sound.afterOnly) return false
        return prayerKey in sound.prayers
    }

    /**
     * The sound chosen for one prayer: the prayer's own choice when it has
     * one, otherwise the one chosen for all prayers, otherwise null (the
     * app's own voice announcement).
     */
    fun soundForPrayer(choice: AdhanChoice, prayerKey: String): AdhanSound? {
        val own = soundById(choice.perPrayer[prayerKey])
        if (own != null && appliesTo(own, prayerKey)) return own
        val all = soundById(choice.sound)
        return if (all != null && appliesTo(all, prayerKey)) all else null
    }

    /**
     * The choice: one recording for every prayer, plus per-prayer overrides.
     *
     * Main's decision (19 Dec): a person who has never chosen starts on the full recording — Ahmed Al-Imadi
     * for the five prayers and Mishary Alafasy for Fajr — because the app now carries those recordings. The
     * short voice alert is the fallback, not the default: it is what plays when a recording cannot (missing
     * file, failed playback), which the service and the receiver both guarantee.
     */
    data class AdhanChoice(
        val sound: String = DEFAULT_SOUND,
        val perPrayer: Map<String, String> = DEFAULT_PER_PRAYER,
    )

    /**
     * Sanitizes a stored choice: an unknown id — or the after-only dua as a
     * prayer sound — becomes [ADHAN_NONE]; a per-prayer entry only survives
     * when the recording applies to that prayer.
     */
    fun sanitizeAdhanChoice(raw: AdhanChoice?): AdhanChoice {
        if (raw == null) return AdhanChoice()
        val sound = if (SOUNDS.any { it.id == raw.sound && !it.afterOnly }) raw.sound else ADHAN_NONE
        val per = raw.perPrayer.entries.mapNotNull { (key, id) ->
            val s = soundById(id)
            if (s != null && appliesTo(s, key)) key to id else null
        }.toMap()
        return AdhanChoice(sound, per)
    }

    fun loadChoice(s: KeyValueStore): AdhanChoice {
        return try {
            val raw = s.get(ADHAN_CHOICE_KEY) ?: return AdhanChoice()
            val j = JSONObject(raw)
            val per = mutableMapOf<String, String>()
            (j.optJSONObject("perPrayer"))?.let { pj ->
                pj.keys().forEach { k -> (pj.opt(k) as? String)?.let { v -> per[k] = v } }
            }
            sanitizeAdhanChoice(AdhanChoice(j.optString("sound", ADHAN_NONE), per))
        } catch (e: Exception) {
            AdhanChoice()
        }
    }

    fun saveChoice(s: KeyValueStore, choice: AdhanChoice) {
        val clean = sanitizeAdhanChoice(choice)
        val j = JSONObject().put("sound", clean.sound).put("perPrayer", JSONObject(clean.perPrayer))
        s.set(ADHAN_CHOICE_KEY, j.toString())
    }

    /**
     * Whether the recording is actually bundled in this build: a recording
     * listed but not present is NOT offered (the React HEAD-probe rule, via
     * a raw-resource lookup here). [rawExists] is the caller's
     * `resources.getIdentifier(name, "raw", packageName) != 0`.
     */
    fun availableSounds(rawExists: (String) -> Boolean): List<AdhanSound> =
        SOUNDS.filter { !it.afterOnly && rawExists(it.rawName) }

    /** The dua that plays after the adhan, when it is bundled. */
    fun availableAfterDua(rawExists: (String) -> Boolean): AdhanSound? =
        SOUNDS.find { it.afterOnly && rawExists(it.rawName) }
}
