package eg.rafeeq.app.notif

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.os.Build

/**
 * Channel ids and names from utils/notificationPrefs.js (adhanChannelFor + ensureAdhanChannel).
 *
 * Sound: there is no bundled adhan in this build. The prayer channels carry no sound of their own, so each
 * one alerts with the phone's own notification sound, and the tone channel keeps the device default. The ids,
 * names and importance are the legacy ones, so an install that already has these channels keeps them.
 */
object NotifChannels {
    fun withVibSuffix(id: String, vib: Boolean) = if (vib) id else "${id}_novib"

    /** prayer key, Arabic label, channel prefix (PRAYER_VOICES[].channelId). */
    val PRAYERS = listOf(
        Triple("Fajr", "الفجر", "rafeeq_prayer_voice_fajr_v6"),
        Triple("Dhuhr", "الظهر", "rafeeq_prayer_voice_dhuhr_v6"),
        Triple("Asr", "العصر", "rafeeq_prayer_voice_asr_v6"),
        Triple("Maghrib", "المغرب", "rafeeq_prayer_voice_maghrib_v6"),
        Triple("Isha", "العشاء", "rafeeq_prayer_voice_isha_v6"),
    )
    val SILENT_CHANNEL = "rafeeq_adhan_silent_v3"

    /**
     * The foreground-service notification while a recorded adhan (and the dua after it) is playing: the visible
     * row with the «إيقاف» action. IMPORTANCE_LOW on purpose — the adhan itself is the sound, this row must not
     * make one of its own — and no vibration. One channel, no vibration variants: a playing row never vibrates.
     */
    val ADHAN_PLAYING_CHANNEL = "rafeeq_adhan_playing_v1"

    /** Only the phone's own default tone: the custom tones were removed by the user's ruling on 5 Dec. */
    val TONES = listOf(
        Triple("default", "النغمة الافتراضية للموبايل", "rafeeq_family_default_v2"),
    )

    fun adhanChannelId(prayer: String, silent: Boolean, vib: Boolean): String =
        if (silent) withVibSuffix(SILENT_CHANNEL, vib)
        else withVibSuffix(PRAYERS.firstOrNull { it.first == prayer }?.third ?: PRAYERS[0].third, vib)

    fun toneChannelId(toneId: String, vib: Boolean): String =
        withVibSuffix(TONES.firstOrNull { it.first == toneId }?.third ?: TONES[0].third, vib)

    /** Creates the adhan and tone channels (both vibration variants), as ensureAdhanChannel does. No-op below Android 8. */
    fun ensure(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        // The playing row for a recorded adhan: low importance, no sound, no vibration — the adhan is the sound.
        nm.createNotificationChannel(NotificationChannel(ADHAN_PLAYING_CHANNEL, "الأذان قيد التشغيل", NotificationManager.IMPORTANCE_LOW).apply {
            description = "إشعار الأذان أثناء تشغيله، مع زر إيقاف"
            setSound(null, null)
            enableVibration(false)
        })
        for (vib in listOf(true, false)) {
            val sfx = if (vib) "" else " (بدون هزاز)"
            nm.createNotificationChannel(NotificationChannel(withVibSuffix(SILENT_CHANNEL, vib), "تنبيهات الصلاة الصامتة$sfx", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "تنبيهات مواقيت الصلاة بدون صوت"; enableVibration(vib)
            })
            PRAYERS.forEach { meta ->
                // No setSound: the channel alerts with the phone's notification sound, which is what the owner
                // hears on each prayer until a recorded adhan is chosen.
                nm.createNotificationChannel(NotificationChannel(withVibSuffix(meta.third, vib), "تنبيه صلاة ${meta.second}$sfx", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "تنبيه صوتي لوقت صلاة ${meta.second} بنغمة إشعارات الجهاز"
                    enableVibration(vib)
                })
            }
            TONES.forEach { meta ->
                val ch = NotificationChannel(withVibSuffix(meta.third, vib), "إشعارات رفيق (افتراضي)$sfx", NotificationManager.IMPORTANCE_DEFAULT)
                ch.description = "يستخدم نغمة النظام الافتراضية"
                ch.enableVibration(vib)
                nm.createNotificationChannel(ch)
            }
        }
    }
}
