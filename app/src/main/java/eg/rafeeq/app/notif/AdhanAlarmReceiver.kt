package eg.rafeeq.app.notif

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build

/**
 * Fires a scheduled recorded-adhan alarm. One decision, in this order:
 *
 * 1. Too late — more than [AdhanScheduler.GRACE_MILLIS] past the prayer
 *    instant (a Doze-batched inexact alarm, a reboot gap): play nothing,
 *    post the plain prayer notification. A late adhan is worse than none.
 * 2. Recording not bundled — the raw-resource lookup returns 0 (a build
 *    without the .ogg files, or a file removed): the plain notification.
 *    A receiver must never crash on a missing file.
 * 3. Otherwise start [RafeeqAdhanService] in the foreground to play the
 *    recording. An exact alarm is one of the cases where Android lets a
 *    receiver start a foreground service from the background — but a phone
 *    that refuses anyway (background-start restriction) still has to
 *    notify, so a refused start falls back to the plain notification too.
 *
 * The plain notification is the same one [NotifReceiver] posts (same id
 * range, channel, title and body), so the user gets exactly one alert for
 * the prayer whichever path runs.
 */
class AdhanAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val rawName = intent.getStringExtra(EXTRA_RAW) ?: ""
        val scheduledAt = intent.getLongExtra(EXTRA_AT, 0L)
        val now = System.currentTimeMillis()
        val late = scheduledAt > 0L && now - scheduledAt > AdhanScheduler.GRACE_MILLIS
        val resId = if (rawName.isNotEmpty() && AdhanAudioStore.isAvailable(ctx, rawName)) 1 else 0
        if (late || resId == 0) {
            postPlain(ctx, intent)
            return
        }
        val svc = Intent(ctx, RafeeqAdhanService::class.java)
            .setAction(RafeeqAdhanService.ACTION_PLAY)
            .putExtra(RafeeqAdhanService.EXTRA_RAW, rawName)
            .putExtra(RafeeqAdhanService.EXTRA_AFTER, intent.getStringExtra(EXTRA_AFTER) ?: "")
            .putExtra(RafeeqAdhanService.EXTRA_TITLE, intent.getStringExtra(EXTRA_TITLE) ?: "")
            .putExtra(RafeeqAdhanService.EXTRA_BODY, intent.getStringExtra(EXTRA_BODY) ?: "")
            .putExtra(RafeeqAdhanService.EXTRA_SOUND_LABEL, intent.getStringExtra(EXTRA_SOUND_LABEL) ?: "")
            .putExtra(RafeeqAdhanService.EXTRA_PRAYER, intent.getStringExtra(EXTRA_PRAYER) ?: "")
        try {
            if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(svc) else ctx.startService(svc)
        } catch (e: Exception) {
            // The service could not start (background-start restriction on some phones): the alert still fires.
            android.util.Log.w("RafeeqAdhan", "could not start adhan service for $rawName", e)
            postPlain(ctx, intent)
        }
    }

    private fun postPlain(ctx: Context, intent: Intent) {
        val id = intent.getIntExtra(EXTRA_ID, 0)
        val title = intent.getStringExtra(EXTRA_TITLE) ?: return
        val channel = intent.getStringExtra(EXTRA_CHANNEL) ?: return
        // The advice line travels in the intent; dropping it here made the fallback read differently from the
        // adhan it replaced (Gemini review, 23 Dec).
        val body = intent.getStringExtra(EXTRA_BODY) ?: ""
        NotifReceiver.post(ctx, id, title, channel, body)
    }

    companion object {
        const val EXTRA_ID = "adhan_alarm_id"
        const val EXTRA_PRAYER = "prayer"
        const val EXTRA_AT = "scheduled_at_millis"
        const val EXTRA_RAW = "raw_name"
        const val EXTRA_AFTER = "after_dua_raw_name"
        const val EXTRA_CHANNEL = "channel"
        const val EXTRA_TITLE = "title"
        const val EXTRA_BODY = "body"
        const val EXTRA_SOUND_LABEL = "sound_label"
    }
}
