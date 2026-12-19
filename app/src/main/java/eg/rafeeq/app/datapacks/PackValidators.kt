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
        "remote-config" -> remoteConfig(json) != null
        "prayerCard" -> eg.rafeeq.app.widget.PrayerCardBackground.isValidPack(json)
        "cardTemplates" -> eg.rafeeq.app.cards.PublishedDailyCards.isValidPack(json)
        // The studio document is rejected whole when one asset is wrong, exactly as the web and the publish
        // endpoint decide it, so a bad publish never replaces the last good one on a device.
        "profileAssets" -> eg.rafeeq.app.profile.ProfileAssetsLogic.studio(documentOf(json)) != null
        // customAvatars, and the six data packs (services, offices, schools, bus-data, train-fares, products),
        // fall through to true on purpose. Their gate is DataPacks.installHashData: the shape of the row array
        // and a published row count that may not be thinner than the bundled file. A per-field validator here
        // would be a second opinion that the installer then has to agree with, and the installer is the one that
        // decides whether a screen still renders.
        "customAvatars" -> true
        else -> true
    }

    /** The API may store a document inside its {document: …} envelope; the validators judge the document. */
    private fun documentOf(json: JSONObject): JSONObject = json.optJSONObject("document") ?: json
}
