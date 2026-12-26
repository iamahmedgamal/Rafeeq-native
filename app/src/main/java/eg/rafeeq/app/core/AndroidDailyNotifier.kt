package eg.rafeeq.app.core

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import eg.rafeeq.app.notif.NotifChannels
import eg.rafeeq.app.notif.NotifReceiver
import eg.rafeeq.app.profile.NotifPrefsStore
import eg.rafeeq.app.storage.PrefsStore
import eg.rafeeq.app.worship.KhatmaReminder
import org.json.JSONObject
import java.time.Instant
import java.time.ZoneId

/**
 * The repeating local notification the app promises, on the same alarm path as everything else: one alarm at the next
 * occurrence of the chosen time, and [NotifReceiver] arms the following one when it fires, so a reminder set once
 * keeps going without the app being opened.
 *
 * Every armed reminder is also persisted (id -> time/title/body). Alarms do not survive a reboot, an app update, or
 * a clock/timezone change, and the repeat-after-fire chain cannot restart itself if the pending alarm was the one
 * that died — before this, a daily reminder set once silently stopped at the first reboot unless something else
 * (the khatma time in the store) happened to re-arm it. [rearmAll] is called from the boot receiver and the
 * six-hourly replan worker, so every daily reminder comes back, not only the khatma one.
 *
 * It returns false only when there is nothing to arm: an unusable time, no alarm service, or a system that refuses
 * the alarm outright. The caller shows its own note in that case, which is what the legacy does.
 */
class AndroidDailyNotifier(private val ctx: Context) : DailyNotifier {
    override fun scheduleDaily(id: Int, hour: Int, minute: Int, title: String, body: String): Boolean {
        // Latin digits on purpose (Gemini review, 23 Dec): String.format uses the default locale, so on an
        // ar_EG phone this produced «٠٩:٣٠», KhatmaReminder's Latin regex refused it, and every daily reminder
        // silently failed to arm.
        val time = "%02d:%02d".format(java.util.Locale.US, hour, minute)
        // The "today or tomorrow" rule already lives in KhatmaReminder, tested there; this reuses it rather than
        // growing a second copy of it.
        val at = KhatmaReminder.nextOccurrence(time, Instant.now(), ZoneId.systemDefault())?.toEpochMilli() ?: return false
        NotifChannels.ensure(ctx)
        // The user's vibration choice applies here too; it used to be hard-coded on.
        val vibration = try { NotifPrefsStore.get(PrefsStore(ctx)).vibration } catch (e: Exception) { true }
        val channel = NotifChannels.toneChannelId("default", vibration)
        val pi = pending(id, title, body, channel, hour, minute)
        if (ctx.getSystemService(Context.ALARM_SERVICE) == null) return false
        if (AlarmPlan.setResult(ctx, at, pi) == AlarmPlan.Outcome.FAILED) return false
        persist(id, hour, minute, title, body)
        return true
    }

    /**
     * One alarm at [atMillis], on the same path as the daily one: same channel, same vibration choice, same
     * [NotifReceiver]. Nothing is persisted for re-arm because nothing repeats — a one-shot that a reboot lost is a
     * reminder the person will set again, not one the app should silently move.
     */
    override fun scheduleOnce(id: Int, atMillis: Long, title: String, body: String): Boolean {
        if (atMillis <= System.currentTimeMillis()) return false
        NotifChannels.ensure(ctx)
        val vibration = try { NotifPrefsStore.get(PrefsStore(ctx)).vibration } catch (e: Exception) { true }
        val channel = NotifChannels.toneChannelId("default", vibration)
        val i = Intent(ctx, NotifReceiver::class.java)
            .putExtra("id", id).putExtra("title", title).putExtra("body", body).putExtra("channel", channel)
            .putExtra("repeatDaily", false)
        val pi = PendingIntent.getBroadcast(ctx, id, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        if (ctx.getSystemService(Context.ALARM_SERVICE) == null) return false
        if (AlarmPlan.setResult(ctx, atMillis, pi) == AlarmPlan.Outcome.FAILED) return false
        return true
    }

    override fun cancel(id: Int) {
        forget(id)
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

    private fun store() = eg.rafeeq.app.storage.SealedPrefs.of(ctx, PREFS)

    private fun persist(id: Int, hour: Int, minute: Int, title: String, body: String) {
        try {
            val all = JSONObject(store().getString(KEY, "{}"))
            all.put(id.toString(), JSONObject().put("h", hour).put("m", minute).put("t", title).put("b", body))
            store().putString(KEY, all.toString())
        } catch (e: Exception) { }
    }

    private fun forget(id: Int) {
        try {
            val all = JSONObject(store().getString(KEY, "{}"))
            all.remove(id.toString())
            store().putString(KEY, all.toString())
        } catch (e: Exception) { }
    }

    companion object {
        private const val PREFS = "rafeeq_daily_notifs"
        private const val KEY = "armed"

        /**
         * Re-arms every persisted daily reminder at its next occurrence. Idempotent: the same request code and
         * extras replace the pending alarm, so calling it at boot and again from the worker sets one alarm each.
         * A malformed row is dropped rather than crashing the boot path.
         */
        fun rearmAll(ctx: Context) {
            try {
                val raw = eg.rafeeq.app.storage.SealedPrefs.of(ctx, PREFS).getStringOrNull(KEY) ?: return
                val all = JSONObject(raw)
                val notifier = AndroidDailyNotifier(ctx)
                val ids = all.keys()
                while (ids.hasNext()) {
                    val k = ids.next()
                    val row = all.optJSONObject(k) ?: continue
                    val id = k.toIntOrNull() ?: continue
                    notifier.scheduleDaily(id, row.optInt("h", 8), row.optInt("m", 0), row.optString("t"), row.optString("b"))
                }
            } catch (e: Exception) { }
        }
    }
}
