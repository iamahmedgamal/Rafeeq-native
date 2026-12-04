package eg.rafeeq.app.notif

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import eg.rafeeq.app.profile.NotifPrefs
import eg.rafeeq.app.worship.PrayerCalendar
import eg.rafeeq.app.worship.PrayerDay
import java.time.ZoneId

/**
 * Prayer notifications: the plan half of writeWorshipNotifications (utils/notificationPrefs.js 417-459).
 * Ids are 9200 + dayIndex*5 + prayerIndex over the next 7 days, the same range the legacy app cancels each time.
 */
object PrayerScheduler {
    const val BASE_ID = 9200
    const val DAYS = 7
    val PRAYERS = listOf("Fajr" to "الفجر", "Dhuhr" to "الظهر", "Asr" to "العصر", "Maghrib" to "المغرب", "Isha" to "العشاء")

    data class Planned(val id: Int, val prayer: String, val atMillis: Long, val silent: Boolean)

    fun plan(days: List<PrayerDay>, prefs: NotifPrefs, nowMillis: Long, zone: ZoneId = PrayerCalendar.EGYPT): List<Planned> {
        val out = mutableListOf<Planned>()
        days.take(DAYS).forEachIndexed { di, day ->
            PRAYERS.forEachIndexed { pi, (key, _) ->
                val mode = prefs.prayers[key] ?: "adhan"
                if (mode == "off") return@forEachIndexed
                val at = PrayerCalendar.prayerInstant(day.dateKey, day.timings[key], day.timezone?.let { ZoneId.of(it) } ?: zone) ?: return@forEachIndexed
                if (at.toEpochMilli() <= nowMillis) return@forEachIndexed
                out += Planned(BASE_ID + di * 5 + pi, key, at.toEpochMilli(), mode != "adhan" || prefs.adhanStyle == "silent")
            }
        }
        return out
    }

    fun cancelAll(ctx: Context) {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        for (id in BASE_ID until BASE_ID + DAYS * 5) {
            val pi = pending(ctx, id, "", "", true)
            am.cancel(pi); pi.cancel()
        }
    }

    private fun pending(ctx: Context, id: Int, title: String, channel: String, cancel: Boolean = false): PendingIntent {
        val i = Intent(ctx, NotifReceiver::class.java).putExtra("id", id).putExtra("title", title).putExtra("channel", channel)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(ctx, id, i, flags)
    }

    /** Schedules the plan, replacing whatever was there. Exact when the system allows it, otherwise inexact. */
    fun schedule(ctx: Context, planned: List<Planned>, prefs: NotifPrefs) {
        NotifChannels.ensure(ctx)
        cancelAll(ctx)
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val exact = android.os.Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
        for (p in planned) {
            val label = PRAYERS.first { it.first == p.prayer }.second
            val channel = NotifChannels.adhanChannelId(p.prayer, p.silent, prefs.vibration)
            val pi = pending(ctx, p.id, "حان الآن وقت صلاة $label", channel)
            try {
                if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, p.atMillis, pi)
                else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, p.atMillis, pi)
            } catch (e: SecurityException) { }
        }
    }
}
