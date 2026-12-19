package eg.rafeeq.app.notif

import android.app.Notification
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import eg.rafeeq.app.R

/** Fires a scheduled prayer notification. The body is the legacy one (writeWorshipNotifications). */
class NotifReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val id = intent.getIntExtra("id", 0)
        val title = intent.getStringExtra("title") ?: return
        val channel = intent.getStringExtra("channel") ?: return
        val body = intent.getStringExtra("body") ?: DEFAULT_BODY
        post(ctx, id, title, channel, body)
        try {
            // A daily reminder arms its own next occurrence: this is what makes "every day at 20:00" survive without
            // the app being opened again.
            if (intent.getBooleanExtra("repeatDaily", false)) {
                eg.rafeeq.app.core.AndroidDailyNotifier(ctx.applicationContext ?: ctx)
                    .scheduleDaily(id, intent.getIntExtra("hour", 8), intent.getIntExtra("minute", 0), title, body)
            }
            if (intent.getBooleanExtra("repeatAdvice", false)) {
                AdviceScheduler.rescheduleAfterFire(ctx, id, title, body, intent.getIntExtra("isoDay", 0), intent.getIntExtra("hour", 8), intent.getIntExtra("minute", 0), channel)
            }
        } catch (e: Exception) {
            android.util.Log.w("RafeeqNotif", "could not re-arm notification $id", e)
        }
    }

    companion object {
        // The slogan is gone (Muse, 19 Dec): it fired five times a day and added nothing over the title. But an
        // empty body is not the answer either — DEFAULT_BODY is what every notification that arrives without its
        // own words falls back to, so emptying it would have left any other kind of alert with a title and a blank
        // line. The two prayer paths pass their own line (see PrayerScheduler and AdhanAlarmReceiver); this is the
        // neutral body for anything that arrives without one.
        const val DEFAULT_BODY = "إشعار من رفيق"

        /**
         * Posts a plain prayer notification — the one path for the notification alarm and for an adhan alarm
         * whose recording cannot play (late, missing, or the service refused). A receiver must not crash, but
         * a notification that never appeared used to leave nothing at all behind to diagnose. The swallow
         * stays; the reason now survives.
         */
        /**
         * A reminder's words are built when it is scheduled, in whatever language the app was in then.
         * Someone who switched to English must not get an Arabic reminder, so the words are translated
         * at post time from the language actually stored on the device. English in, English out: tr()
         * returns an unknown key unchanged, so a body that is already English is left alone.
         */
        private fun localized(ctx: Context, text: String): String {
            val lang = runCatching { eg.rafeeq.app.storage.PrefsStore(ctx).get("rfq_lang") }.getOrNull()
            if (lang != "en") return text
            val before = eg.rafeeq.app.i18n.Strings.lang
            eg.rafeeq.app.i18n.Strings.lang = "en"
            return try { eg.rafeeq.app.i18n.WorshipChrome.tr(text) } finally { eg.rafeeq.app.i18n.Strings.lang = before }
        }

        fun post(ctx: Context, id: Int, title: String, channel: String, body: String = DEFAULT_BODY) {
            val title = localized(ctx, title)
            val body = localized(ctx, body)
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            try {
                val b = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(ctx, channel) else @Suppress("DEPRECATION") Notification.Builder(ctx)
                val open = ctx.packageManager.getLaunchIntentForPackage(ctx.packageName)
                if (open != null) b.setContentIntent(android.app.PendingIntent.getActivity(ctx, 0, open, android.app.PendingIntent.FLAG_IMMUTABLE))
                // Below Android 8 there are no channels, so everything the channel would have carried rides on the
                // notification itself: the prayer's voice, the silence of a silent channel, the vibration choice,
                // and a priority that actually surfaces a prayer alert (the builder default is neither).
                if (Build.VERSION.SDK_INT < 26) {
                    @Suppress("DEPRECATION")
                    b.setPriority(if (NotifChannels.isPrayerChannel(channel)) Notification.PRIORITY_HIGH else Notification.PRIORITY_DEFAULT)
                    val voice = NotifChannels.soundUriForChannel(ctx, channel)
                    when {
                        voice != null -> b.setSound(voice)
                        NotifChannels.isSilentChannel(channel) -> b.setSound(null)
                        else -> b.setDefaults(Notification.DEFAULT_SOUND)
                    }
                    if (NotifChannels.wantsVibration(channel)) b.setVibrate(longArrayOf(0, 250, 150, 250))
                }
                nm.notify(id, b.setSmallIcon(R.drawable.ic_stat_rafeeq).setContentTitle(title).setContentText(body)
                    .setStyle(Notification.BigTextStyle().bigText(body)).setAutoCancel(true).build())
            } catch (e: Exception) {
                android.util.Log.w("RafeeqNotif", "could not post notification $id", e)
            }
        }
    }
}
