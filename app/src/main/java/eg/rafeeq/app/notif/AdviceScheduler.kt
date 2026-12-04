package eg.rafeeq.app.notif

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import eg.rafeeq.app.profile.AdvicePolicy
import eg.rafeeq.app.profile.NotifPrefs
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * Advice reminders: NotifPlan picks which templates are allowed (cap, category, quiet hours) and AdviceDays says
 * which real day each fires on. Ids are 9300 + position, the range the legacy app cancels each run.
 */
object AdviceScheduler {
    const val BASE_ID = 9300
    const val MAX_IDS = 40

    data class Planned(
        val id: Int, val templateId: String, val atMillis: Long, val title: String, val body: String,
        val silent: Boolean, val isoDay: Int, val hour: Int, val minute: Int, val targetTab: String,
    )

    fun plan(
        templates: List<SmartTemplate>, prefs: NotifPrefs, policy: AdvicePolicy, now: ZonedDateTime,
    ): List<Planned> {
        val asAdvice = templates.map { AdviceTemplate(it.id, it.cat, it.weekday, it.hour, it.minute, it.enabled) }
        val chosen = NotifPlan.advicePlan(asAdvice, prefs.smart, policy.enabled, policy.maxPerDay, prefs.quietHours)
        return chosen.mapNotNull { pick ->
            val tpl = templates.firstOrNull { it.id == pick.template } ?: return@mapNotNull null
            val hour = if (tpl.hour == 0) 8 else tpl.hour.coerceIn(0, 23)
            val at = AdviceDays.nextFire(AdviceTemplate(tpl.id, tpl.cat, tpl.weekday, hour, tpl.minute, tpl.enabled), now)
            Planned(pick.id, tpl.id, at.toInstant().toEpochMilli(), tpl.title, tpl.body, pick.silent, AdviceDays.isoDay(AdviceTemplate(tpl.id, tpl.cat, tpl.weekday, tpl.hour, tpl.minute, tpl.enabled)), hour, tpl.minute, tpl.targetTab)
        }
    }

    fun cancelAll(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        for (id in BASE_ID until BASE_ID + MAX_IDS) {
            val pi = pending(ctx, id, "", "", 0, 0, 0, "", true)
            am.cancel(pi); pi.cancel()
        }
    }

    fun pending(ctx: Context, id: Int, title: String, body: String, isoDay: Int, hour: Int, minute: Int, channel: String, cancel: Boolean = false): PendingIntent {
        val i = Intent(ctx, NotifReceiver::class.java).putExtra("id", id).putExtra("title", title).putExtra("body", body)
            .putExtra("channel", channel).putExtra("isoDay", isoDay).putExtra("hour", hour).putExtra("minute", minute)
            .putExtra("repeatAdvice", !cancel)
        return PendingIntent.getBroadcast(ctx, id, i, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
    }

    fun schedule(ctx: Context, planned: List<Planned>, prefs: NotifPrefs) {
        NotifChannels.ensure(ctx)
        cancelAll(ctx)
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val exact = android.os.Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        for (p in planned) {
            val channel = if (p.silent) NotifChannels.withVibSuffix(NotifChannels.SILENT_CHANNEL, prefs.vibration) else NotifChannels.toneChannelId(prefs.appTone, prefs.vibration)
            val pi = pending(ctx, p.id, p.title, p.body, p.isoDay, p.hour, p.minute, channel)
            try {
                if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, p.atMillis, pi)
                else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, p.atMillis, pi)
            } catch (e: SecurityException) { }
        }
    }

    /** After one fires, the next one is set the same way, seven days out for a weekly template and one day out for a daily one. */
    fun rescheduleAfterFire(ctx: Context, id: Int, title: String, body: String, isoDay: Int, hour: Int, minute: Int, channel: String) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val now = ZonedDateTime.now(ZoneId.systemDefault())
        val tpl = AdviceTemplate("", "smartGeneral", isoDay, hour, minute, true)
        val next = AdviceDays.nextFire(tpl, now)
        val pi = pending(ctx, id, title, body, isoDay, hour, minute, channel)
        try { am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), pi) } catch (e: Exception) { }
    }
}
