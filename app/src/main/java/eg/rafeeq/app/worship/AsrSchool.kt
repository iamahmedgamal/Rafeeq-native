package eg.rafeeq.app.worship

import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.i18n.WorshipChrome

/**
 * Which shadow length starts Asr: an explicit setting, never a silent default change.
 *
 * The majority (Shafi'i, Maliki, Hanbali) start Asr when an object's shadow equals its
 * length (factor 1) — what Egypt's published table and this app have always shown, and
 * the default here. The Hanafi school starts Asr at twice the length (factor 2), roughly
 * an hour later in Egypt. A person who follows it picks it; nobody's Asr moves because
 * the app decided for them.
 *
 * The provider (AlAdhan) names the same choice `school`: 0 = Shafi'i, 1 = Hanafi. Only
 * Hanafi is sent, so the default request stays byte-identical to what it was. The stored
 * value is the school's name under the web app's own key (src/utils/asrSchool.js), so a
 * store carried over from the old app resumes on the same pick.
 */
enum class AsrSchool(val id: String, val shadowFactor: Int, val providerSchool: Int, val label: String, val note: String) {
    SHAFI("shafi", 1, 0, WorshipChrome.tr("شافعي (الجمهور)"), WorshipChrome.tr("العصر لما ظل الحاجة يبقى قدّ طولها")),
    HANAFI("hanafi", 2, 1, WorshipChrome.tr("حنفي"), WorshipChrome.tr("العصر لما ظل الحاجة يبقى ضعف طولها"));

    companion object {
        const val KEY = "rfq_asr_school"

        fun of(id: String?): AsrSchool = entries.firstOrNull { it.id == id } ?: SHAFI

        fun read(store: KeyValueStore): AsrSchool = of(store.get(KEY))

        fun save(store: KeyValueStore, school: AsrSchool) = store.set(KEY, school.id)
    }
}
