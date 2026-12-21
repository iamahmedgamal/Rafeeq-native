package eg.rafeeq.app.datapacks

import eg.rafeeq.app.config.remoteConfig
import org.json.JSONObject

/**
 * Per-pack schema gate at install time. A pack with a validator installs
 * only when the WHOLE pack validates; otherwise the download is rejected,
 * the version pointer never flips, and the last-good installed version (or
 * the bundled floor) stays live. Packs without a validator keep the
 * existing hash+size+JSON checks only.
 */
object PackValidators {

    fun isValid(packId: String, json: JSONObject): Boolean = when (packId) {
        // Section flags / points / redeem catalog: same validation the
        // dashboard publish endpoint must run server-side.
        // Every row refused is a damaged publish, not an empty one: it installs only when it still has a row to
        // apply, or when it was published empty on purpose (AppContent.refused, the same rule as the web's
        // appContentRefused). Otherwise the last good document stays live.
        "appContent" -> AppContent.parse(json.toString())?.let { !it.refused() } == true
        "remote-config" -> remoteConfig(json) != null
        "prayerCard" -> eg.rafeeq.app.widget.PrayerCardBackground.isValidPack(json)
        "cardTemplates" -> eg.rafeeq.app.cards.PublishedDailyCards.isValidPack(json)
        // The studio document is rejected whole when one asset is wrong, exactly as the web and the publish
        // endpoint decide it, so a bad publish never replaces the last good one on a device.
        "profileAssets" -> eg.rafeeq.app.profile.ProfileAssetsLogic.studio(documentOf(json)) != null
        "customAvatars" -> true
        // A services publish must still be the catalogue the app can read: the rows live under BUILTIN, and a
        // document without them would replace a working catalogue with a blank directory.
        "services" -> documentOf(json).optJSONArray("BUILTIN")?.length()?.let { it > 0 } == true
        // transitData is judged by the shape its loader needs; an empty object is a failed publish, not an update.
        "transitData" -> documentOf(json).length() > 0
        // An offices publish must still carry offices: an empty list would wipe the nearest-office answer.
        "officesData" -> documentOf(json).optJSONArray("offices")?.length()?.let { it > 0 } == true
        else -> true
    }

    /** The API may store a document inside its {document: …} envelope; the validators judge the document. */
    private fun documentOf(json: JSONObject): JSONObject = json.optJSONObject("document") ?: json
}
