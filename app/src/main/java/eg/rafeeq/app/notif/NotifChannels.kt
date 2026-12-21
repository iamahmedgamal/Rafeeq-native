package eg.rafeeq.app.notif

import eg.rafeeq.app.i18n.WorshipChrome
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.net.Uri
import android.os.Build

/**
 * Prayer notification channels.
 *
 * Each prayer alerts with Ahmed's own short voice announcement for that prayer
 * (res/raw/prayer_fajr.mp3 .. prayer_isha.mp3, «حان الآن موعد أذان …») — never
 * the phone's default tone and never an invented tone. The full recorded adhan
 * is a separate path (RafeeqAdhanService) and is not touched here.
 *
 * Channel ids are v7 on purpose: the v6 channels were already created on
 * existing installs WITHOUT a custom sound, and Android does not let an app
 * change a channel's sound after creation (deleting and recreating the same id
 * restores the old settings). New ids are the only way an upgraded install
 * hears the prayer voice; the v6 channels are deleted so they do not linger
 * in system settings. A user who had customised a v6 channel in system
 * settings will get the new default for v7 — that is the price of fixing the
 * sound, and it is stated here rather than hidden.
 */
object NotifChannels {
    fun withVibSuffix(id: String, vib: Boolean) = if (vib) id else "${id}_novib"

    /**
     * prayer key, Arabic label, channel prefix. The keys and names come from
     * [eg.rafeeq.app.worship.Prayers]; the prefix is derived from the key, which is the same string the five
     * channels have always used (fajr, dhuhr, asr, maghrib, isha). A channel id is permanent once a phone has
     * it, so the derivation is pinned by a test rather than trusted.
     */
    val PRAYERS = eg.rafeeq.app.worship.Prayers.KEYS.map {
        Triple(it, eg.rafeeq.app.worship.Prayers.ARABIC.getValue(it), "rafeeq_prayer_voice_${it.lowercase()}_v7")
    }

    /** The v6 ids, created with no custom sound; deleted on upgrade. */
    private val LEGACY_PRAYER_CHANNELS = listOf(
        "rafeeq_prayer_voice_fajr_v6", "rafeeq_prayer_voice_dhuhr_v6",
        "rafeeq_prayer_voice_asr_v6", "rafeeq_prayer_voice_maghrib_v6",
        "rafeeq_prayer_voice_isha_v6",
    )

    val SILENT_CHANNEL = "rafeeq_adhan_silent_v3"

    /**
     * Silent general/advice notifications. These used to ride the prayer-silent channel, so a silent advice
     * reminder arrived as a high-importance heads-up on a channel named for prayer — and a user who turned that
     * channel off in system settings silenced advice they never asked to silence. Own channel, default importance,
     * no sound.
     */
    val GENERAL_SILENT_CHANNEL = "rafeeq_general_silent_v1"

    /** True for a channel that must make no sound (prayer-silent or general-silent, either vibration variant). */
    fun isSilentChannel(channel: String): Boolean =
        channel.startsWith(SILENT_CHANNEL) || channel.startsWith(GENERAL_SILENT_CHANNEL)

    /** True unless the channel is the no-vibration variant. */
    fun wantsVibration(channel: String): Boolean = !channel.endsWith("_novib")

    /** True for the prayer channels (voice or silent): the ones that alert at high priority below Android 8. */
    fun isPrayerChannel(channel: String): Boolean =
        channel.startsWith(SILENT_CHANNEL) || PRAYERS.any { channel.startsWith(it.third) }

    /**
     * The foreground-service notification while a recorded adhan (and the dua after it) is playing: the visible
     * row with the «إيقاف» action. IMPORTANCE_LOW on purpose — the adhan itself is the sound, this row must not
     * make one of its own — and no vibration. One channel, no vibration variants: a playing row never vibrates.
     */
    val ADHAN_PLAYING_CHANNEL = "rafeeq_adhan_playing_v1"

    /** Only the phone's own default tone for general app notifications (not prayer). */
    val TONES = listOf(
        Triple("default", "النغمة الافتراضية للموبايل", "rafeeq_family_default_v2"),
    )

    /** Raw-resource name of the voice announcement for a prayer key, e.g. Fajr -> prayer_fajr. */
    fun rawNameForPrayer(prayer: String): String = when (prayer) {
        "Dhuhr" -> "prayer_dhuhr"; "Asr" -> "prayer_asr"
        "Maghrib" -> "prayer_maghrib"; "Isha" -> "prayer_isha"
        else -> "prayer_fajr"
    }

    /** android.resource Uri of the voice announcement for a prayer key. */
    fun soundUriForPrayer(ctx: Context, prayer: String): Uri =
        Uri.parse("android.resource://${ctx.packageName}/raw/${rawNameForPrayer(prayer)}")

    /**
     * The sound a channel id should alert with, or null for silent/general
     * channels. Used below Android 8, where there are no channels and the
     * sound rides on the notification itself (minSdk 24).
     */
    fun soundUriForChannel(ctx: Context, channel: String): Uri? =
        PRAYERS.firstOrNull { channel.startsWith(it.third) }?.let { soundUriForPrayer(ctx, it.first) }

    fun adhanChannelId(prayer: String, silent: Boolean, vib: Boolean): String =
        if (silent) withVibSuffix(SILENT_CHANNEL, vib)
        else withVibSuffix(PRAYERS.firstOrNull { it.first == prayer }?.third ?: PRAYERS[0].third, vib)

    fun toneChannelId(toneId: String, vib: Boolean): String =
        withVibSuffix(TONES.firstOrNull { it.first == toneId }?.third ?: TONES[0].third, vib)

    /**
     * True once [ensure] has run in this process. Channels live in the system, not in the app process, so one
     * pass per process is enough: the twenty writes below only have to happen again after the app is restarted
     * (or on a build that adds a channel), never on every notification.
     */
    @Volatile
    private var ensured = false

    /**
     * [ensure], at most once per process, for the paths that must be sure the channel exists before they post.
     *
     * Channels used to be created only inside a scheduling pass ([PrayerScheduler.schedule],
     * [AdviceScheduler.schedule], the daily notifier), so an install whose plan was empty — no cached calendar,
     * every prayer off — had no channels at all, and Android 8+ drops a notification whose channel does not
     * exist without telling the app. Every post path now calls this first.
     */
    fun ensureOnce(ctx: Context) {
        if (ensured) return
        try {
            ensure(ctx)
            ensured = true
        } catch (e: Exception) {
            // A channel that could not be created must never stop the notification that asked for it, and the next
            // call tries again.
            android.util.Log.w("RafeeqNotif", "could not create notification channels", e)
        }
    }

    /** Creates the adhan and tone channels (both vibration variants). No-op below Android 8. */
    fun ensure(ctx: Context) {
        if (Build.VERSION.SDK_INT < 26) return
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        // Upgrade path: drop the sound-less v6 prayer channels (both variants).
        for (legacy in LEGACY_PRAYER_CHANNELS) for (vib in listOf(true, false)) {
            try { nm.deleteNotificationChannel(withVibSuffix(legacy, vib)) } catch (e: Exception) { }
        }
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_NOTIFICATION)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        // The playing row for a recorded adhan: low importance, no sound, no vibration — the adhan is the sound.
        nm.createNotificationChannel(NotificationChannel(ADHAN_PLAYING_CHANNEL, WorshipChrome.tr("الأذان قيد التشغيل"), NotificationManager.IMPORTANCE_LOW).apply {
            description = WorshipChrome.tr("إشعار الأذان أثناء تشغيله، مع زر إيقاف")
            setSound(null, null)
            enableVibration(false)
        })
        for (vib in listOf(true, false)) {
            val sfx = if (vib) "" else WorshipChrome.tr(" (بدون هزاز)")
            nm.createNotificationChannel(NotificationChannel(withVibSuffix(SILENT_CHANNEL, vib), WorshipChrome.tr("تنبيهات الصلاة الصامتة{v}", mapOf("v" to sfx)), NotificationManager.IMPORTANCE_HIGH).apply {
                description = WorshipChrome.tr("تنبيهات مواقيت الصلاة بدون صوت")
                setSound(null, null)
                enableVibration(vib)
            })
            nm.createNotificationChannel(NotificationChannel(withVibSuffix(GENERAL_SILENT_CHANNEL, vib), WorshipChrome.tr("تنبيهات رفيق الصامتة{v}", mapOf("v" to sfx)), NotificationManager.IMPORTANCE_DEFAULT).apply {
                description = WorshipChrome.tr("تنبيهات عامة بدون صوت")
                setSound(null, null)
                enableVibration(vib)
            })
            PRAYERS.forEach { meta ->
                nm.createNotificationChannel(NotificationChannel(withVibSuffix(meta.third, vib), WorshipChrome.tr("تنبيه صلاة {p}{v}", mapOf("p" to WorshipChrome.tr(meta.second), "v" to sfx)), NotificationManager.IMPORTANCE_HIGH).apply {
                    description = WorshipChrome.tr("تنبيه صوتي لوقت صلاة {p}", mapOf("p" to WorshipChrome.tr(meta.second)))
                    setSound(soundUriForPrayer(ctx, meta.first), attrs)
                    enableVibration(vib)
                })
            }
            TONES.forEach { meta ->
                val ch = NotificationChannel(withVibSuffix(meta.third, vib), WorshipChrome.tr("إشعارات رفيق (افتراضي){v}", mapOf("v" to sfx)), NotificationManager.IMPORTANCE_DEFAULT)
                ch.description = WorshipChrome.tr("يستخدم نغمة النظام الافتراضية")
                ch.enableVibration(vib)
                nm.createNotificationChannel(ch)
            }
        }
    }
}
