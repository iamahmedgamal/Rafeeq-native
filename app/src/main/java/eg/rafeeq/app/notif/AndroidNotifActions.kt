package eg.rafeeq.app.notif

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import eg.rafeeq.app.R
import eg.rafeeq.app.profile.NotifActions
import eg.rafeeq.app.profile.NotifCopy
import eg.rafeeq.app.profile.NotifPrefs
import eg.rafeeq.app.worship.Adhan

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
    private val adhanStore: AdhanStore = AdhanStore(ctx),
) : NotifActions {
    /**
     * The shipped chime by default, exactly as legacy previews Fajr. When the user picked the recording instead,
     * the cached file plays, and on a first play the file is fetched first so the second tap is instant and the
     * fifth prayer of the day never depends on the network.
     */
    override fun previewAdhan() {
        if (prefs().adhanStyle == "silent") { setMessage(NotifCopy.SILENT); return }
        setMessage("")
        if (!Adhan.isRecording(prefs().muezzin)) {
            setPreviewPlaying(true)
            if (!sounds.prayer("Fajr") { setPreviewPlaying(false) }) { setPreviewPlaying(false); setMessage(NotifCopy.AUDIO_FAIL) }
            return
        }
        setPreviewPlaying(true)
        setMessage(if (adhanStore.cached()) "" else NotifCopy.ADHAN_PREPARING)
        adhanStore.ensure { file ->
            setMessage("")
            val started = if (file != null) sounds.file(file) { setPreviewPlaying(false) }
                          else sounds.url(Adhan.RECORDING.url) { setPreviewPlaying(false) }
            if (!started) { setPreviewPlaying(false); setMessage(NotifCopy.AUDIO_FAIL) }
        }
    }

    override fun stopAdhan() { sounds.stop(); setPreviewPlaying(false) }

    override fun previewTone(id: String) { setMessage(if (sounds.tone(id) {}) NotifCopy.TONE_OK else NotifCopy.TONE_FAIL) }

    override fun openNotifSettings() {
        val intent = if (Build.VERSION.SDK_INT >= 26) Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
        else Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, android.net.Uri.parse("package:${ctx.packageName}"))
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try { ctx.startActivity(intent) } catch (e: Exception) { }
    }

    override fun testNotification() {
        setMessage(NotifCopy.PREPARING)
        if (!notificationsAllowed()) { setMessage("الإذن مقفول — فعّل الإشعارات من إعدادات الموبايل."); return }
        NotifChannels.ensure(ctx)
        val p = prefs()
        val silent = p.adhanStyle == "silent"
        val channel = NotifChannels.adhanChannelId("Fajr", silent, p.vibration)
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val title = "تجربة تنبيه الصلاة — رفيق"
        val body = if (silent) "تنبيه صامت شغّال بنجاح!" else "حان الآن وقت أذان الفجر — التنبيهات شغّالة بنجاح!"
        Handler(Looper.getMainLooper()).postDelayed({
            try {
                val builder = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(ctx, channel) else @Suppress("DEPRECATION") Notification.Builder(ctx)
                val open = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)
                if (open != null) builder.setContentIntent(PendingIntent.getActivity(ctx, 0, open, PendingIntent.FLAG_IMMUTABLE))
                val n = builder.setSmallIcon(R.drawable.ic_stat_rafeeq).setContentTitle(title).setContentText(body).setAutoCancel(true).build()
                nm.notify(9999, n)
            } catch (e: Exception) { }
        }, 5000)
        setMessage("تم جدولة تنبيه الصلاة. اقفل الشاشة وهيوصلك خلال 5 ثواني.")
    }

    private fun notificationsAllowed(): Boolean {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (!nm.areNotificationsEnabled()) return false
        return Build.VERSION.SDK_INT < 33 || ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS") == android.content.pm.PackageManager.PERMISSION_GRANTED
    }
}
