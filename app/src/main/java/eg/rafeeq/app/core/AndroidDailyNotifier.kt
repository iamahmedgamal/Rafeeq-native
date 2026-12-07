package eg.rafeeq.app.core

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import eg.rafeeq.app.notif.NotifChannels
import eg.rafeeq.app.notif.NotifReceiver
import eg.rafeeq.app.worship.KhatmaReminder
import java.time.Instant
import java.time.ZoneId

/**
 * The repeating local notification the app promises, on the same alarm path as everything else: one alarm at the next
 * occurrence of the chosen time, and [NotifReceiver] arms the following one when it fires, so a reminder set once
 * keeps going without the app being opened.
 *
 * It returns false only when there is nothing to arm: an unusable time, no alarm service, or a system that refuses
 * the alarm outright. The caller shows its own note in that case, which is what the legacy does.
 */
class AndroidDailyNotifier(private val ctx: Context) : DailyNotifier {
    override fun scheduleDaily(id: Int, hour: Int, minute: Int, title: String, body: String): Boolean {
        val time = "%02d:%02d".format(hour, minute)
        // The "today or tomorrow" rule already lives in KhatmaReminder, tested there; this reuses it rather than
        // growing a second copy of it.
        val at = KhatmaReminder.nextOccurrence(time, Instant.now(), ZoneId.systemDefault())?.toEpochMilli() ?: return false
        NotifChannels.ensure(ctx)
        val channel = NotifChannels.toneChannelId("default", true)
        val pi = pending(id, title, body, channel, hour, minute)
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        return try {
            if (android.os.Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            } else {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
            true
        } catch (e: SecurityException) {
            try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi); true } catch (e2: Exception) { false }
        }
    }

    override fun cancel(id: Int) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        // Extras do not take part in PendingIntent matching, only the request code and the intent's identity, so this
        // cancels the one scheduleDaily armed with the same id.
        val pi = pending(id, "", "", "", 0, 0)
        am.cancel(pi)
        pi.cancel()
    }

    private fun pending(id: Int, title: String, body: String, channel: String, hour: Int, minute: Int): PendingIntent {
        val i = Intent(ctx, NotifReceiver::class.java)
            .putExtra("id", id).putExtra("title", title).putExtra("body", body).putExtra("channel", channel)
            .putExtra("repeatDaily", true).putExtra("hour", hour).putExtra("minute", minute)
        return PendingIntent.getBroadcast(ctx, id, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }
}
