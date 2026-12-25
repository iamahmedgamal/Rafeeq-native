package eg.rafeeq.app.notif

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import eg.rafeeq.app.core.AlarmPlan

/**
 * The recorded-adhan alarms: the scheduling half of the React AdhanScheduler
 * (fortnight of exact alarms, daily top-up, reboot replan, 15-minute grace,
 * foreground service with a stop action), fitted to the native shape that
 * already exists instead of rebuilt beside it.
 *
 * - Window: the same 7-day window [PrayerScheduler] plans, rebuilt by the
 *   same single writer ([NotifReplan]) on launch, on a settings change, on a
 *   calendar refresh, on boot / app update / clock change ([BootReceiver]),
 *   and every 6 hours by [ReplanWork]. There is no separate adhan replan:
 *   the adhan alarms are part of the prayer plan, so they cannot drift
 *   apart from it.
 * - Exactness: [AlarmPlan.set] — exact (`setExactAndAllowWhileIdle`) when
 *   the system grants SCHEDULE_EXACT_ALARM, inexact otherwise, and never a
 *   silent throw. The settings sheet already tells the user when the grant
 *   is missing and offers the system screen ([ExactAlarms]).
 * - Grace: [GRACE_MILLIS] — an alarm that fires more than 15 minutes late
 *   plays nothing; the receiver posts the plain prayer notification instead.
 *   A late adhan is worse than no adhan.
 * - Ids: 9600 + dayIndex*5 + prayerIndex, a range of their own next to the
 *   9200 notification alarms, so one prayer never carries two alarms and a
 *   cancel can never take the other's.
 *
 * Nothing here names an R.raw resource: the recording travels as a string
 * name and is resolved with `resources.getIdentifier` at fire time, so this
 * file — and the whole app — compiles with no .ogg file in the tree. Until
 * the three recordings land (real checkout, see ADHAN-HANDOFF.md), no adhan
 * alarm is ever scheduled and every prayer keeps the plain notification.
 */
object AdhanScheduler {
    const val BASE_ID = 9600

    /** An alarm that fires more than this late plays no adhan — the plain notification fires instead. */
    const val GRACE_MILLIS = 15 * 60 * 1000L

    /** Schedules one recorded-adhan alarm. Returns true when the alarm was set exactly. */
    fun scheduleOne(
        ctx: Context, p: PrayerScheduler.Planned, channel: String, title: String, body: String = "",
    ): Boolean = scheduleOneResult(ctx, p, channel, title, body) == AlarmPlan.Outcome.EXACT

    fun scheduleOneResult(
        ctx: Context, p: PrayerScheduler.Planned, channel: String, title: String, body: String = "",
    ): AlarmPlan.Outcome {
        val rawName = p.adhanRawName ?: return AlarmPlan.Outcome.FAILED
        val soundLabel = adhanSoundLabel(ctx, rawName)
        val i = Intent(ctx, AdhanAlarmReceiver::class.java)
            .putExtra(AdhanAlarmReceiver.EXTRA_ID, p.id)
            .putExtra(AdhanAlarmReceiver.EXTRA_PRAYER, p.prayer)
            .putExtra(AdhanAlarmReceiver.EXTRA_AT, p.atMillis)
            .putExtra(AdhanAlarmReceiver.EXTRA_RAW, rawName)
            .putExtra(AdhanAlarmReceiver.EXTRA_AFTER, p.afterDuaRawName ?: "")
            .putExtra(AdhanAlarmReceiver.EXTRA_CHANNEL, channel)
            .putExtra(AdhanAlarmReceiver.EXTRA_TITLE, title)
            .putExtra(AdhanAlarmReceiver.EXTRA_BODY, body)
            .putExtra(AdhanAlarmReceiver.EXTRA_SOUND_LABEL, soundLabel)
        val pi = PendingIntent.getBroadcast(
            ctx, adhanAlarmId(p.id), i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return AlarmPlan.setResult(ctx, p.atMillis, pi)
    }

    /** The alarm's request code: the adhan range, so it can never collide with the 9200 notification alarms. */
    fun adhanAlarmId(prayerAlarmId: Int): Int = BASE_ID + (prayerAlarmId - PrayerScheduler.BASE_ID)

    /** The display name of a recording for the playing notification, from the catalogue (no resource lookup). */
    private fun adhanSoundLabel(ctx: Context, rawName: String): String =
        eg.rafeeq.app.profile.AdhanSounds.SOUNDS.firstOrNull { it.rawName == rawName }?.label
            ?: eg.rafeeq.app.i18n.NotificationsChrome.trIn(ctx, "الأذان")

    fun cancelAll(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        for (id in BASE_ID until BASE_ID + PrayerScheduler.DAYS * 5) {
            val i = Intent(ctx, AdhanAlarmReceiver::class.java)
            val pi = PendingIntent.getBroadcast(
                ctx, id, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            am.cancel(pi); pi.cancel()
        }
    }
}
