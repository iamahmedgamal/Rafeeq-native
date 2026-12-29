package eg.rafeeq.app.dawn

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import eg.rafeeq.app.R
import eg.rafeeq.app.i18n.DawnChrome

/**
 * Fires the Fajr alarm — the only thing that puts [DawnAlarmActivity] in front of a person.
 *
 * Until 28 Dec nothing did: the screen existed, compiled and had a manifest entry, and no scheduler, receiver or
 * entry point ever started it (main, 28 Dec — a feature that could not be reached).
 *
 * Two attempts at the screen, because neither one is reliable on every phone:
 *  1. [Context.startActivity] straight at the activity — what an exact alarm is usually allowed to do.
 *  2. A full-screen-intent notification on [CHANNEL] — the documented path over the lock screen, and the one that
 *     survives a phone which refuses a background activity start. Android 10+ refuses that silently, without an
 *     exception, so the refusal cannot be caught: the second attempt is what keeps the alarm reachable.
 *
 * Which attempt actually arrived is logged by [DawnAlarmActivity] from the intent it was created with, so the
 * answer comes from the phone that ran it, never from this receiver's guess.
 *
 * Late (more than [DawnAlarmPolicy.GRACE_MILLIS]): no screen and no sound. A Fajr screen at 9am for a 5am prayer is worse than a
 * quiet morning — the rule [eg.rafeeq.app.notif.AdhanAlarmReceiver] already applies to the adhan.
 */
class DawnAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(ctx: Context, intent: Intent) {
        val now = System.currentTimeMillis()
        // A backup ring is the same screen asked again, so it takes the same path; what differs is the decision to
        // ring at all, which [DawnRing] answers instead of the grace window.
        if (intent.getBooleanExtra(EXTRA_RING, false)) {
            onBackupRing(ctx, now)
            return
        }
        val at = intent.getLongExtra(EXTRA_AT, 0L)
        if (!DawnAlarmPolicy.shouldSurface(at, now)) {
            android.util.Log.i(TAG, "late by ${(now - at) / 1000}s: no screen, no sound")
            return
        }
        val direct = Intent(ctx, DawnAlarmActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(EXTRA_VIA, VIA_ACTIVITY)
        try {
            ctx.startActivity(direct)
        } catch (e: Exception) {
            // Not proof of failure: a phone that blocks the start usually does not throw. Logged, and the
            // notification below is the path that still reaches the person.
            android.util.Log.w(TAG, "startActivity refused", e)
        }
        postFullScreen(ctx)
        // The morning is not proved yet - the ladder has not been answered - so the chain's first link is armed now.
        // A phone that never gets there (the person proves it, or the sun rises) simply stops at the next link.
        armNext(ctx, now)
    }

    /**
     * A backup ring: ring again only while the morning is unproved and the sun is down, then arm the next one.
     *
     * Everything it needs is asked, not remembered: the switch, today's sunrise from the cached days, and whether
     * the ladder already proved this morning. That is what makes a ring armed before a reboot still correct after
     * one, and a ring armed before the person got up silent after they did.
     */
    private fun onBackupRing(ctx: Context, now: Long) {
        val days = eg.rafeeq.app.worship.ui.WorshipCache.calendar(eg.rafeeq.app.storage.PrefsStore(ctx))
        val sunrise = DawnScheduler.sunriseMillis(days, now)
        if (sunrise == null) {
            android.util.Log.i(TAG, "no sunrise for today in the cache: ring chain stops")
            DawnScheduler.cancelRing(ctx)
            return
        }
        val today = java.time.Instant.ofEpochMilli(now)
            .atZone(eg.rafeeq.app.worship.PrayerCalendar.EGYPT).toLocalDate().toString()
        val proved = try {
            DawnStore(ctx).attempts().any { it.day == today && it.proved }
        } catch (e: Exception) {
            false
        }
        if (!DawnRing.shouldRing(now, sunrise, proved, DawnScheduler.enabled(ctx))) {
            android.util.Log.i(TAG, "ring not surfaced: proved=$proved sunrise=$sunrise")
            DawnScheduler.cancelRing(ctx)
            return
        }
        val direct = Intent(ctx, DawnAlarmActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            .putExtra(EXTRA_VIA, VIA_ACTIVITY)
        try {
            ctx.startActivity(direct)
        } catch (e: Exception) {
            android.util.Log.w(TAG, "ring startActivity refused", e)
        }
        postFullScreen(ctx)
        armNext(ctx, now)
    }

    /** Arms the next ring from the same cached days; a failure here must never stop the screen that just went up. */
    private fun armNext(ctx: Context, now: Long) {
        try {
            val days = eg.rafeeq.app.worship.ui.WorshipCache.calendar(eg.rafeeq.app.storage.PrefsStore(ctx))
            DawnScheduler.armNextRing(ctx, days, now)
        } catch (e: Exception) {
            android.util.Log.w(TAG, "arming the next ring failed", e)
        }
    }

    private fun postFullScreen(ctx: Context) {
        try {
            val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
            ensureChannel(nm)
            val screen = Intent(ctx, DawnAlarmActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                .putExtra(EXTRA_VIA, VIA_FULLSCREEN)
            val pi = PendingIntent.getActivity(
                ctx, REQ_SCREEN, screen,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val b = if (Build.VERSION.SDK_INT >= 26) {
                Notification.Builder(ctx, CHANNEL)
            } else {
                @Suppress("DEPRECATION")
                Notification.Builder(ctx)
            }
            b.setSmallIcon(R.drawable.ic_stat_rafeeq)
                .setContentTitle(DawnChrome.tr("منبه الفجر"))
                .setContentText(DawnChrome.tr("المنبه مايقفلش غير لما تثبت إنك قمت"))
                .setContentIntent(pi)
                .setFullScreenIntent(pi, true)
                .setCategory(Notification.CATEGORY_ALARM)
                .setAutoCancel(true)
            if (Build.VERSION.SDK_INT < 26) {
                @Suppress("DEPRECATION")
                b.setPriority(Notification.PRIORITY_HIGH)
            }
            nm.notify(NOTIF_ID, b.build())
            android.util.Log.i(TAG, "path: startActivity tried, full-screen notification posted")
        } catch (e: Exception) {
            // A receiver must never throw: a failed post still leaves the direct start above as the attempt.
            android.util.Log.w(TAG, "could not post the full-screen alarm", e)
        }
    }

    private fun ensureChannel(nm: NotificationManager) {
        if (Build.VERSION.SDK_INT < 26) return
        if (nm.getNotificationChannel(CHANNEL) != null) return
        val ch = NotificationChannel(CHANNEL, DawnChrome.tr("منبه الفجر"), NotificationManager.IMPORTANCE_HIGH)
        ch.description = DawnChrome.tr("المنبه مايقفلش غير لما تثبت إنك قمت")
        ch.setShowBadge(false)
        // The screen is the alarm. The channel carries the full-screen intent that gets it there, and stays the
        // system's alarm category so a Do Not Disturb profile treats it like an alarm, not like a chat message.
        nm.createNotificationChannel(ch)
    }

    companion object {
        const val CHANNEL = "rafeeq_dawn_alarm_v1"
        const val NOTIF_ID = 9710
        const val REQ_SCREEN = 9711

        const val EXTRA_AT = "dawn_at_millis"

        /** True on a backup ring: the chain asking the same question again, not the Fajr instant itself. */
        const val EXTRA_RING = "dawn_ring"

        /** Which attempt created the screen; [DawnAlarmActivity] logs it so the phone answers the question. */
        const val EXTRA_VIA = "dawn_via"
        const val VIA_ACTIVITY = "startActivity"
        const val VIA_FULLSCREEN = "fullScreenIntent"

        private const val TAG = "RafeeqDawn"
    }
}
