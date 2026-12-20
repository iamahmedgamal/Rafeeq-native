package eg.rafeeq.app.notif

import eg.rafeeq.app.i18n.WorshipChrome
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import eg.rafeeq.app.profile.AdhanSounds.AdhanChoice
import eg.rafeeq.app.profile.AdhanSounds
import eg.rafeeq.app.profile.NotifPrefs
import eg.rafeeq.app.worship.PrayerCalendar
import eg.rafeeq.app.worship.PrayerDay
import java.time.ZoneId

/**
 * Prayer notifications: the plan half of writeWorshipNotifications (utils/notificationPrefs.js 417-459).
 * Ids are 9200 + dayIndex*5 + prayerIndex over the next 7 days, the same range the legacy app cancels each time.
 *
 * Recorded adhan: a prayer whose mode is audible (not "off", not silent, adhanStyle not "silent") and whose
 * chosen recording is actually bundled in this build ([AdhanSounds.soundForPrayer] + the raw-resource lookup)
 * is NOT given to [NotifReceiver]. Its alarm goes to [AdhanAlarmReceiver] instead (ids 9600+, [AdhanScheduler]),
 * which starts [RafeeqAdhanService] to play the recording. Everything else — the default voice announcement,
 * silent prayers, a build without the .ogg files — keeps the old notification path exactly as it was.
 */
object PrayerScheduler {
    const val BASE_ID = 9200
    const val DAYS = 7
    /** Key and untranslated name come from [eg.rafeeq.app.worship.Prayers]; the alarm ids stay here. */
    val PRAYERS = eg.rafeeq.app.worship.Prayers.KEYS.map { it to eg.rafeeq.app.worship.Prayers.ARABIC.getValue(it) }

    /**
     * [adhanRawName] is the bundled raw-resource name (without the extension) of the recording to play for this
     * prayer, or null when this prayer keeps the plain notification (the default voice announcement, a silent
     * prayer, or a build without the recording). [afterDuaRawName] is the after-adhan dua, played when the adhan
     * ends and only when it is bundled. Both are looked up at plan time through [rawExists] — a name, never an
     * R.raw reference — so this file compiles with no .ogg file in the tree.
     */
    data class Planned(
        val id: Int, val prayer: String, val atMillis: Long, val silent: Boolean,
        val adhanRawName: String? = null, val afterDuaRawName: String? = null
    )

    /**
     * [adhanChoice] is the user's recorded-adhan choice (own key `rfq_adhan_sound_v1`); [rawExists] is the
     * caller's `resources.getIdentifier(name, "raw", packageName) != 0`. Both default to "no recording", so a
     * caller that does not know about adhan (and every existing test) plans exactly what it planned before.
     */
    fun plan(
        days: List<PrayerDay>, prefs: NotifPrefs, nowMillis: Long, zone: ZoneId = PrayerCalendar.EGYPT,
        adhanChoice: AdhanChoice = AdhanChoice(), rawExists: (String) -> Boolean = { false }
    ): List<Planned> {
        val out = mutableListOf<Planned>()
        days.take(DAYS).forEachIndexed { di, day ->
            // A high-latitude day the chosen rule could not put in order is never called to.
            if (!eg.rafeeq.app.worship.HighLatitude.dayUsable(day)) return@forEachIndexed
            PRAYERS.forEachIndexed { pi, (key, _) ->
                val mode = prefs.prayers[key] ?: "silent"
                if (mode == "off") return@forEachIndexed
                // A stored timezone is data, not a promise: a bad id must fall
                // back to the plan's zone, never crash the whole replan.
                val dayZone = day.timezone?.takeIf { it.isNotBlank() }
                    ?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: zone
                val at = PrayerCalendar.prayerInstant(day.dateKey, day.timings[key], dayZone) ?: return@forEachIndexed
                if (at.toEpochMilli() <= nowMillis) return@forEachIndexed
                val silent = mode != "adhan" || prefs.adhanStyle == "silent"
                // A recording sounds only for an audible prayer, only when it applies to this prayer, and only
                // when its file is actually bundled — the picker's rule, applied again at plan time so a stale
                // stored choice can never schedule a file that is not in the build.
                val sound = if (!silent) AdhanSounds.soundForPrayer(adhanChoice, key)
                    ?.takeIf { rawExists(it.rawName) } else null
                val afterDua = if (sound != null) AdhanSounds.availableAfterDua(rawExists)?.rawName else null
                out += Planned(BASE_ID + di * 5 + pi, key, at.toEpochMilli(), silent, sound?.rawName, afterDua)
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
        AdhanScheduler.cancelAll(ctx)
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
        var exact = 0
        var inexact = 0
        var adhanAlarms = 0
        for (p in planned) {
            val label = PRAYERS.first { it.first == p.prayer }.second
            val channel = NotifChannels.adhanChannelId(p.prayer, p.silent, prefs.vibration)
            val title = WorshipChrome.tr("حان الآن وقت صلاة {p}", mapOf("p" to WorshipChrome.tr(label)))
            if (p.adhanRawName != null) {
                // One alarm per prayer, not two: the recorded adhan replaces the plain notification alarm for
                // this prayer. The receiver posts that same notification itself when the recording cannot play
                // (late, missing, or the service refused), so the user never loses the alert.
                adhanAlarms++
                if (AdhanScheduler.scheduleOne(ctx, p, channel, title)) exact++ else inexact++
            } else {
                val pi = pending(ctx, p.id, title, channel)
                // One shared decision, so a phone without the exact-alarm grant still gets the alarm, just not exact.
                if (eg.rafeeq.app.core.AlarmPlan.set(ctx, p.atMillis, pi)) exact++ else inexact++
            }
        }
        // One line the person can read in «تنبيهات الصلاة»: when the plan was last written, how many days it
        // covers and how many alarms it holds. Without it, a phone that scheduled nothing looks exactly like a
        // phone that is working, and the only way to find out was a prayer arriving in silence.
        AdhanScheduleStatus.record(ctx, planned.size, adhanAlarms, exact, inexact)
    }
}

