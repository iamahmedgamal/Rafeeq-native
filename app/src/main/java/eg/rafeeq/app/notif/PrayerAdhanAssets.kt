package eg.rafeeq.app.notif

import android.content.Context
import android.net.Uri

/**
 * The ONE table that says which bundled recording sounds for which prayer.
 *
 * Muse's five recordings (2026-12-16, ~3 s each, byte-verified against the files in res/raw) are the sound of
 * the prayer channel itself, not a full adhan: a notification plays seconds, not three minutes. Everything
 * that depends on the order — the channel ids, the sound each channel carries, the migration, the settings
 * rows — is built from [ASSET_BY_PRAYER] and nothing else, so the day Muse's order arrives only this map
 * changes.
 *
 * The map below is VERIFIED, not guessed: each clip says its own prayer in the first seconds («حان الآن موعد
 * أذان المغرب.» …), transcribed one file at a time on 2026-12-16, and every clip matches the file of the same
 * name already in res/raw. Muse's own ordering (01 Fajr, 02 Dhuhr, 03 Asr, 04 Maghrib, 05 Isha) was wrong and
 * would have put the Maghrib call on Fajr; the filenames and this table are the correct mapping.
 */
object PrayerAdhanAssets {

    /** prayer key -> raw resource name (no extension). */
    val ASSET_BY_PRAYER: Map<String, String> = linkedMapOf(
        "Fajr" to "prayer_fajr",
        "Dhuhr" to "prayer_dhuhr",
        "Asr" to "prayer_asr",
        "Maghrib" to "prayer_maghrib",
        "Isha" to "prayer_isha",
    )

    fun rawNameFor(prayer: String): String? = ASSET_BY_PRAYER[prayer]

    /** The `android.resource://` uri of a prayer's recording, or null when this build does not carry it. */
    fun soundUri(ctx: Context, prayer: String): Uri? {
        val name = rawNameFor(prayer) ?: return null
        val resId = ctx.resources.getIdentifier(name, "raw", ctx.packageName)
        if (resId == 0) return null
        return Uri.parse("android.resource://${ctx.packageName}/raw/$name")
    }
}
