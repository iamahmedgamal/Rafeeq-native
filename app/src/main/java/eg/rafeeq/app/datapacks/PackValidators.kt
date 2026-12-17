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
        else -> true
    }
}
