package eg.rafeeq.app.notif

import eg.rafeeq.app.i18n.WorshipChrome
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import eg.rafeeq.app.R
import eg.rafeeq.app.profile.NotifActions
import eg.rafeeq.app.profile.NotifCopy
import eg.rafeeq.app.profile.NotifPrefs

/**
 * Device side of the notifications sheet: sound preview, the system notification settings, and the 5-second test
 * notification. Message strings are the legacy ones from App.jsx 654-726 and notificationPrefs.js scheduleTestNotification.
 */
class AndroidNotifActions(
    private val ctx: Context,
    private val prefs: () -> NotifPrefs,
    private val sounds: SoundPreviews,
    private val setPreviewPlaying: (Boolean) -> Unit,
    private val setMessage: (String) -> Unit,
) : NotifActions {
    override fun previewAdhan() {
        if (prefs().adhanStyle == "silent") { setMessage(NotifCopy.SILENT); return }
        setMessage("")
        setPreviewPlaying(true)
        if (!sounds.prayer("Fajr") { setPreviewPlaying(false) }) { setPreviewPlaying(false); setMessage(NotifCopy.AUDIO_FAIL) }
    }

    /**
     * The tick behind every toggle in the sheet. It is the platform's own haptic rather than a pattern of ours,
     * and it stays silent when the user has turned touch vibration off in system settings: that is their choice.
     * A device with no vibrator, or one that refuses the effect, gets silence rather than a crash.
     */
    override fun haptic() {
        try {
            if (Settings.System.getInt(ctx.contentResolver, Settings.System.HAPTIC_FEEDBACK_ENABLED, 1) != 1) return
            val vib: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
                (ctx.getSystemService(VibratorManager::class.java))?.defaultVibrator
            } else {
                @Suppress("DEPRECATION")
                ctx.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
            }
            if (vib == null || !vib.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= 29) vib.vibrate(VibrationEffect.createPredefined(VibrationEffect.EFFECT_TICK))
            else @Suppress("DEPRECATION") vib.vibrate(12L)
        } catch (e: Exception) {
        }
    }

    override fun stopAdhan() { sounds.stop(); setPreviewPlaying(false) }

    override fun openNotifSettings() {
        val intent = if (Build.VERSION.SDK_INT >= 26) Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
        else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${ctx.packageName}"))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { ctx.startActivity(intent) } catch (e: Exception) { }
    }

    override fun testNotification() {
        setMessage(NotifCopy.PREPARING)
        if (!notificationsAllowed()) { setMessage(WorshipChrome.tr("الإذن مقفول — فعّل الإشعارات من إعدادات الموبايل.")); return }
        NotifChannels.ensure(ctx)
        val p = prefs()
        val silent = p.adhanStyle == "silent"
        val channel = NotifChannels.adhanChannelId("Fajr", silent, p.vibration)
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val title = WorshipChrome.tr("تجربة تنبيه الصلاة — رفيق")
        val body = if (silent) WorshipChrome.tr("تنبيه صامت شغّال بنجاح!") else WorshipChrome.tr("حان الآن وقت أذان الفجر — التنبيهات شغّالة بنجاح!")
        Handler(Looper.getMainLooper()).postDelayed({
            try {
                val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(ctx, channel) else @Suppress("DEPRECATION") Notification.Builder(ctx)
                val open = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)
                if (open != null) builder.setContentIntent(PendingIntent.getActivity(ctx, 0, open, PendingIntent.FLAG_IMMUTABLE))
                if (Build.VERSION.SDK_INT < 26 && !silent) builder.setSound(NotifChannels.soundUriForPrayer(ctx, "Fajr"))
                val n = builder.setSmallIcon(R.drawable.ic_stat_rafeeq).setContentTitle(title).setContentText(body).setAutoCancel(true).build()
                nm.notify(9999, n)
            } catch (e: Exception) { }
        }, 5000)
        setMessage(WorshipChrome.tr("تم جدولة تنبيه الصلاة. اقفل الشاشة وهيوصلك خلال 5 ثواني."))
    }

    private fun notificationsAllowed(): Boolean {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.areNotificationsEnabled()) return false
        return Build.VERSION.SDK_INT < 33 || ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS") == android.content.pm.PackageManager.PERMISSION_GRANTED
    }
}
