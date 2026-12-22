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
        // Empty by default, but a prayer alert no longer uses the default: Ahmed (22 Dec) asked for the full
        // sentence on top and one line of advice under it, so PrayerScheduler now sends both. Muse's 19 Dec "no
        // body" note is superseded by that — the line is one sentence, not a slogan repeated in the title.
        const val DEFAULT_BODY = ""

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
            if (text.isEmpty()) return text
            eg.rafeeq.app.i18n.NotificationsChrome.syncLang(ctx)
            if (eg.rafeeq.app.i18n.Strings.lang != "en") return text
            // The reminder's own words first (a smart template), then the worship vocabulary the prayer
            // titles and the khatma reminder already carry.
            return eg.rafeeq.app.i18n.NotificationsChrome.en[text]
                ?: eg.rafeeq.app.i18n.WorshipChrome.tr(text)
        }

        fun post(ctx: Context, id: Int, title: String, channel: String, body: String = DEFAULT_BODY) {
            // A receiver must never throw. The localization used to run before the guard below, and it reads the
            // store — which is sealed, and a sealed read can fail on a phone whose key is not available. One
            // exception there escaped post() entirely: no notification, no log line a person can reach, and the
            // prayer arriving in silence. Everything is inside the guard now, and the channel is created first so
            // a post can never land on a channel the system does not know (Android 8+ drops it silently).
            try {
                val shownTitle = localized(ctx, title)
                val shownBody = localized(ctx, body)
                NotifChannels.ensureOnce(ctx)
                val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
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
                nm.notify(id, b.setSmallIcon(R.drawable.ic_stat_rafeeq).setContentTitle(shownTitle).setContentText(shownBody)
                    .setStyle(Notification.BigTextStyle().bigText(shownBody)).setAutoCancel(true).build())
            } catch (e: Exception) {
                android.util.Log.w("RafeeqNotif", "could not post notification $id", e)
                // The reason survives on the device: «تنبيهات الصلاة» says the last post failed instead of
                // looking exactly like a phone that is working.
                runCatching { AdhanScheduleStatus.recordFailure(ctx, "post: " + (e.javaClass.simpleName)) }
            }
        }
    }
}
