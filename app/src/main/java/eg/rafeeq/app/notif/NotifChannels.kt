package eg.rafeeq.app.notif

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build
import eg.rafeeq.app.R

/**
 * Channel ids and names from utils/notificationPrefs.js (adhanChannelFor + ensureAdhanChannel).
 * Sound comes from res/raw, the same mp3 files the legacy app serves from /audio.
 */
object NotifChannels {
    fun withVibSuffix(id: String, vib: Boolean) = if (vib) id else "${id}_novib"

    /** prayer key, Arabic label, channel prefix (PRAYER_VOICES[].channelId), raw resource. */
    val PRAYERS = listOf(
        Triple("Fajr", "الفجر", "rafeeq_prayer_voice_fajr_v6") to R.raw.prayer_fajr,
        Triple("Dhuhr", "الظهر", "rafeeq_prayer_voice_dhuhr_v6") to R.raw.prayer_dhuhr,
        Triple("Asr", "العصر", "rafeeq_prayer_voice_asr_v6") to R.raw.prayer_asr,
        Triple("Maghrib", "المغرب", "rafeeq_prayer_voice_maghrib_v6") to R.raw.prayer_maghrib,
        Triple("Isha", "العشاء", "rafeeq_prayer_voice_isha_v6") to R.raw.prayer_isha,
    )
    val SILENT_CHANNEL = "rafeeq_adhan_silent_v3"

    /** APP_TONES[].channelId in legacy order; `default` has no sound file. */
    val TONES = listOf(
        Triple("tone1", "نغمة رفيق (رسالة)", "rafeeq_family_tone_1_v7") to R.raw.rafeeq_tone_1,
        Triple("tone2", "نغمة خفيفة", "rafeeq_family_tone_2_v7") to R.raw.rafeeq_tone_2,
        Triple("tone3", "نغمة تنبيه", "rafeeq_family_tone_3_v7") to R.raw.rafeeq_tone_3,
        Triple("tone4", "نغمة ناعمة", "rafeeq_family_tone_4_v7") to R.raw.rafeeq_tone_4,
        Triple("tone5", "نغمة ودّية", "rafeeq_family_tone_5_v7") to R.raw.rafeeq_tone_5,
        Triple("tone6", "نغمة دافئة (جديدة)", "rafeeq_family_tone_6_v7") to R.raw.rafeeq_tone_6,
        Triple("default", "النغمة الافتراضية للموبايل", "rafeeq_family_default_v2") to null,
    )

    fun adhanChannelId(prayer: String, silent: Boolean, vib: Boolean): String =
        if (silent) withVibSuffix(SILENT_CHANNEL, vib)
        else withVibSuffix(PRAYERS.firstOrNull { it.first.first == prayer }?.first?.third ?: PRAYERS[0].first.third, vib)

    fun toneChannelId(toneId: String, vib: Boolean): String =
        withVibSuffix(TONES.firstOrNull { it.first.first == toneId }?.first?.third ?: TONES[0].first.third, vib)

    fun soundUri(ctx: Context, res: Int): Uri = Uri.parse("android.resource://${ctx.packageName}/$res")

    /** Creates the adhan and tone channels (both vibration variants), as ensureAdhanChannel does. No-op below Android 8. */
    fun ensure(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val attrs = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build()
        for (vib in listOf(true, false)) {
            val sfx = if (vib) "" else " (بدون هزاز)"
            nm.createNotificationChannel(NotificationChannel(withVibSuffix(SILENT_CHANNEL, vib), "تنبيهات الصلاة الصامتة$sfx", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "تنبيهات مواقيت الصلاة بدون صوت"; enableVibration(vib)
            })
            PRAYERS.forEach { (meta, res) ->
                nm.createNotificationChannel(NotificationChannel(withVibSuffix(meta.third, vib), "تنبيه صلاة ${meta.second}$sfx", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "تنبيه صوتي لوقت صلاة ${meta.second}"
                    setSound(soundUri(ctx, res), attrs); enableVibration(vib)
                })
            }
            TONES.forEach { (meta, res) ->
                val ch = if (res == null) NotificationChannel(withVibSuffix(meta.third, vib), "إشعارات رفيق (افتراضي)$sfx", NotificationManager.IMPORTANCE_DEFAULT)
                else NotificationChannel(withVibSuffix(meta.third, vib), "نغمة رفيق — ${meta.second}$sfx", NotificationManager.IMPORTANCE_DEFAULT).apply { setSound(soundUri(ctx, res), attrs) }
                ch.description = if (res == null) "يستخدم نغمة النظام الافتراضية" else "نغمة إشعارات التطبيق والعائلة"
                ch.enableVibration(vib)
                nm.createNotificationChannel(ch)
            }
        }
    }
}
