package eg.rafeeq.app.dawn

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import eg.rafeeq.app.core.AlarmPlan
import eg.rafeeq.app.notif.PrayerScheduler
import eg.rafeeq.app.storage.PrefsStore
import eg.rafeeq.app.worship.PrayerCalendar
import eg.rafeeq.app.worship.PrayerDay
import java.time.Instant
import java.time.ZoneId

/**
 * The scheduling half of the Fajr alarm: one exact alarm at the Fajr instant, aimed at [DawnAlarmReceiver].
 *
 * The time is never computed here. [PrayerScheduler.nextFajrMillis] answers it from the same cached [PrayerDay]
 * rows the prayer alarms and the widget read, so the alarm cannot disagree with the card a person looks at.
 *
 * Who re-arms it: [eg.rafeeq.app.notif.NotifReplan] — the one writer of the prayer window. Boot, app launch, every
 * resume, a calendar refresh, a settings change and the six-hourly top-up all rebuild the window, and the Fajr
 * alarm is rebuilt in the same pass from the same days. A second scheduler would be a second thing to keep in
 * step, and the day it fell behind the phone would go quiet with nothing said.
 *
 * Exactness comes from [AlarmPlan], which sets an exact alarm when the system grants SCHEDULE_EXACT_ALARM and an
 * inexact one when it does not — never a silent throw. The outcome is returned and logged so the settings row can
 * say which one it got instead of promising precision the phone did not give.
 *
 * Off means off: the switch lives under [KEY_ENABLED], and while it is off every pass cancels instead of setting.
 */
object DawnScheduler {

    /** The switch's own key, so the alarm's state is not borrowed from a notification preference. */
    const val KEY_ENABLED = "rfq_dawn_alarm_v1"

    private const val REQ_ALARM = 9720
    private const val REQ_RING = 9721
    private const val TAG = "RafeeqDawn"

    fun enabled(ctx: Context): Boolean = PrefsStore(ctx).get(KEY_ENABLED) == "1"

    fun setEnabled(ctx: Context, on: Boolean) {
        PrefsStore(ctx).set(KEY_ENABLED, if (on) "1" else "0")
    }

    /**
     * Arms the next Fajr from [days]. Returns the outcome the system actually gave; [AlarmPlan.Outcome.FAILED]
     * when the switch is off or the cache holds no Fajr ahead, and in both of those cases whatever was armed before
     * is cancelled — an alarm left over from yesterday is worse than none.
     */
    fun schedule(
        ctx: Context,
        days: List<PrayerDay>,
        nowMillis: Long = System.currentTimeMillis(),
        zone: ZoneId = PrayerCalendar.EGYPT,
    ): AlarmPlan.Outcome {
        if (!enabled(ctx)) {
            cancel(ctx)
            return AlarmPlan.Outcome.FAILED
        }
        val at = PrayerScheduler.nextFajrMillis(days, nowMillis, zone)
        if (at == null) {
            cancel(ctx)
            android.util.Log.w(TAG, "no Fajr ahead in the cached days: nothing set")
            return AlarmPlan.Outcome.FAILED
        }
        return setAt(ctx, at)
    }

    /** Arms one alarm at [atMillis]. The request code is this alarm's own, so a cancel can never take another's. */
    fun setAt(ctx: Context, atMillis: Long): AlarmPlan.Outcome {
        val i = Intent(ctx, DawnAlarmReceiver::class.java)
            .putExtra(DawnAlarmReceiver.EXTRA_AT, atMillis)
        val pi = PendingIntent.getBroadcast(
            ctx, REQ_ALARM, i,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val outcome = AlarmPlan.setResult(ctx, atMillis, pi)
        android.util.Log.i(TAG, "Fajr alarm $outcome for ${Instant.ofEpochMilli(atMillis)}")
        return outcome
    }

    fun cancel(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = PendingIntent.getBroadcast(
            ctx, REQ_ALARM, Intent(ctx, DawnAlarmReceiver::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        am.cancel(pi)
        pi.cancel()
    }

    /** The call [eg.rafeeq.app.notif.NotifReplan] makes. A failure here must never take the prayer plan down with it. */
    fun replan(ctx: Context, days: List<PrayerDay>, nowMillis: Long = System.currentTimeMillis()) {
        try {
            schedule(ctx, days, nowMillis)
            // A phone that reboots inside the window - Fajr has rung, the sun is not up, the ladder is unanswered -
            // must pick the chain back up here, or the reboot would quietly end the alarm's morning.
            if (enabled(ctx)) armNextRing(ctx, days, nowMillis) else cancelRing(ctx)
        } catch (e: Exception) {
            android.util.Log.w(TAG, "Fajr replan failed", e)
        }
    }

    /**
     * Sunrise on the day the phone is living, from the same cached rows the alarm reads.
     *
     * The backup ring stops here: a Fajr screen at 9am is worse than a quiet morning, and [DawnRing] refuses to arm
     * anything that would land on or after this instant.
     */
    fun sunriseMillis(
        days: List<PrayerDay>,
        nowMillis: Long = System.currentTimeMillis(),
        zone: ZoneId = PrayerCalendar.EGYPT,
    ): Long? {
        val dayKey = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate().toString()
        val day = days.firstOrNull { it.dateKey == dayKey } ?: return null
        val dayZone = day.timezone?.takeIf { it.isNotBlank() }?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: zone
        return PrayerCalendar.prayerInstant(day.dateKey, day.timings[SUNRISE_KEY], dayZone)?.toEpochMilli()
    }

    /**
     * Arms one backup ring.
     *
     * `setAndAllowWhileIdle` and not `setRepeating`: a repeating alarm is deferred to the next maintenance window in
     * Doze, which is the one time of day this alarm cannot afford to slip. The chain re-arms itself from
     * [DawnAlarmReceiver], so one armed ring is the whole schedule.
     */
    fun armRing(ctx: Context, atMillis: Long) {
        // Through AlarmPlan like every other alarm in this app: it is the one place that sets one, it already asks
        // for `setAndAllowWhileIdle` when the exact grant is missing, and AlarmPlanTest fails the build on a second
        // caller. A refused ring is reported, never thrown - the morning's alarm must not go down with it.
        val outcome = AlarmPlan.setResult(ctx, atMillis, ringPending(ctx))
        android.util.Log.i(TAG, "backup ring $outcome for ${Instant.ofEpochMilli(atMillis)}")
    }

    fun cancelRing(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return
        val pi = ringPending(ctx)
        am.cancel(pi)
        pi.cancel()
    }

    /**
     * Arms the next ring if the window is open: after Fajr, before sunrise, unproved and switched on.
     *
     * Called from three places on purpose - the Fajr alarm itself, every ring, and [replan] (so a phone that reboots
     * inside the window picks the chain back up). All three ask [DawnRing] the same question.
     */
    fun armNextRing(
        ctx: Context,
        days: List<PrayerDay>,
        nowMillis: Long = System.currentTimeMillis(),
        zone: ZoneId = PrayerCalendar.EGYPT,
    ): Long? {
        val sunrise = sunriseMillis(days, nowMillis, zone) ?: return null
        val today = Instant.ofEpochMilli(nowMillis).atZone(zone).toLocalDate().toString()
        val proved = try {
            DawnStore(ctx).attempts().any { it.day == today && it.proved }
        } catch (e: Exception) {
            false
        }
        val next = DawnRing.nextRingAt(nowMillis, sunrise, proved, enabled(ctx)) ?: return null
        armRing(ctx, next)
        return next
    }

    private fun ringPending(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(
            ctx, REQ_RING,
            Intent(ctx, DawnAlarmReceiver::class.java).putExtra(DawnAlarmReceiver.EXTRA_RING, true),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    /** The timings key for sunrise, spelled exactly as a day's timings map spells it. */
    private const val SUNRISE_KEY = "Sunrise"

}
