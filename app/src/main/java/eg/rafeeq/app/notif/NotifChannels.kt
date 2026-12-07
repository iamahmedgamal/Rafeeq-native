package eg.rafeeq.app.notif

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build

/**
 * Channel ids and names from utils/notificationPrefs.js (adhanChannelFor + ensureAdhanChannel).
 *
 * Sound: every prayer channel plays its own recording through [AdhanSound]. Until this change the channels carried
 * no sound at all, so each prayer alerted with the phone's own notification tone while the sheet offered «صوت» and
 * stored a muezzin. The recordings were in the app the whole time and were never connected to anything.
 *
 * The `_v7` suffix is load bearing. A channel's sound is fixed when the channel is first created and
 * createNotificationChannel cannot change it afterwards, so an install that already holds `_v6` would keep the
 * tone for ever no matter what this file said. A new id is the only way to reach it. Bump the suffix again if a
 * recording is ever replaced, and bump [AdhanSound.VERSION] with it.
 */
object NotifChannels {
    fun withVibSuffix(id: String, vib: Boolean) = if (vib) id else "${id}_novib"

    private const val NOVIB = "_novib"

    /** prayer key, Arabic label, channel prefix (PRAYER_VOICES[].channelId). */
    val PRAYERS = listOf(
        Triple("Fajr", "الفجر", "rafeeq_prayer_voice_fajr_v7"),
        Triple("Dhuhr", "الظهر", "rafeeq_prayer_voice_dhuhr_v7"),
        Triple("Asr", "العصر", "rafeeq_prayer_voice_asr_v7"),
        Triple("Maghrib", "المغرب", "rafeeq_prayer_voice_maghrib_v7"),
        Triple("Isha", "العشاء", "rafeeq_prayer_voice_isha_v7"),
    )
    val SILENT_CHANNEL = "rafeeq_adhan_silent_v3"

    /** Only the phone's own default tone: the custom tones were removed by the user's ruling on 5 Dec. */
    val TONES = listOf(
        Triple("default", "النغمة الافتراضية للموبايل", "rafeeq_family_default_v2"),
    )

    /**
     * The prayer channels as they were before they carried the recordings. Nothing creates them any more. They are
     * here so an alarm the previous build already scheduled can be posted to the channel that does have the adhan,
     * and so [ensure] can take them away afterwards.
     */
    private val SUPERSEDED = mapOf(
        "rafeeq_prayer_voice_fajr_v6" to "rafeeq_prayer_voice_fajr_v7",
        "rafeeq_prayer_voice_dhuhr_v6" to "rafeeq_prayer_voice_dhuhr_v7",
        "rafeeq_prayer_voice_asr_v6" to "rafeeq_prayer_voice_asr_v7",
        "rafeeq_prayer_voice_maghrib_v6" to "rafeeq_prayer_voice_maghrib_v7",
        "rafeeq_prayer_voice_isha_v6" to "rafeeq_prayer_voice_isha_v7",
    )

    /** Maps a channel id an older build wrote into a scheduled alarm onto the id that carries the adhan today. */
    fun resolve(id: String): String {
        val novib = id.endsWith(NOVIB)
        val base = if (novib) id.dropLast(NOVIB.length) else id
        return withVibSuffix(SUPERSEDED[base] ?: base, !novib)
    }

    fun adhanChannelId(prayer: String, silent: Boolean, vib: Boolean): String =
        if (silent) withVibSuffix(SILENT_CHANNEL, vib)
        else withVibSuffix(PRAYERS.firstOrNull { it.first == prayer }?.third ?: PRAYERS[0].third, vib)

    fun toneChannelId(toneId: String, vib: Boolean): String =
        withVibSuffix(TONES.firstOrNull { it.first == toneId }?.third ?: TONES[0].third, vib)

    /** Creates the adhan and tone channels (both vibration variants), as ensureAdhanChannel does. No-op below Android 8. */
    fun ensure(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        // Copied once, outside the vibration loop, so each recording is written to app storage once rather than twice.
        val sounds = PRAYERS.associate { it.first to AdhanSound.ensure(ctx, it.first) }
        for (vib in listOf(true, false)) {
            val sfx = if (vib) "" else " (بدون هزاز)"
            nm.createNotificationChannel(NotificationChannel(withVibSuffix(SILENT_CHANNEL, vib), "تنبيهات الصلاة الصامتة$sfx", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "تنبيهات مواقيت الصلاة بدون صوت"; enableVibration(vib)
            })
            PRAYERS.forEach { meta ->
                val ch = NotificationChannel(withVibSuffix(meta.third, vib), "تنبيه صلاة ${meta.second}$sfx", NotificationManager.IMPORTANCE_HIGH)
                ch.description = "أذان صوتي لوقت صلاة ${meta.second}"
                // A copy that could not be made leaves the channel on the phone's own tone rather than on silence:
                // a prayer that makes no sound at all is worse than one that makes the wrong sound.
                sounds[meta.first]?.let { ch.setSound(it, AdhanSound.ATTRIBUTES) }
                ch.enableVibration(vib)
                nm.createNotificationChannel(ch)
            }
            TONES.forEach { meta ->
                val ch = NotificationChannel(withVibSuffix(meta.third, vib), "إشعارات رفيق (افتراضي)$sfx", NotificationManager.IMPORTANCE_DEFAULT)
                ch.description = "يستخدم نغمة النظام الافتراضية"
                ch.enableVibration(vib)
                nm.createNotificationChannel(ch)
            }
        }
        // Removed only after the new channels exist and after [resolve] can redirect an alarm that still names an
        // old one, so nothing can be posted to a channel that is gone. A category in system settings that can never
        // fire is a control that can only be answered wrongly, which is why they do not simply stay behind.
        SUPERSEDED.keys.forEach {
            nm.deleteNotificationChannel(it)
            nm.deleteNotificationChannel(it + NOVIB)
        }
    }
}
