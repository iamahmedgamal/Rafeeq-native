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

    /** The Arabic name of a prayer from its key, or null for a key this app does not know. */
    internal fun prayerLabel(key: String?): String? =
        PRAYERS.firstOrNull { it.first.equals(key, ignoreCase = true) }?.second

    /**
     * The one place the adhan notification's title is written, so no path can carry a different sentence.
     *
     * With a prayer it is «حان الآن موعد أذان الظهر» — his own phrasing from his voice note of 7 Dec, and the
     * template the web repo pins with tests/adhanWordingIsHisPhrase.test.mjs. Without one there is nothing honest to
     * put after «أذان», so it says «حان الآن موعد الصلاة» and names no prayer. The sentence the web test rejects,
     * «حان الآن وقت صلاة», is not produced anywhere: it used to be the plain-notification fallback in
     * RafeeqAdhanService, and a fallback that ships a rejected sentence is still a rejected sentence reaching a phone.
     */
    internal fun adhanTitle(prayerLabel: String?): String =
        if (prayerLabel.isNullOrBlank()) WorshipChrome.tr("حان الآن موعد الصلاة")
        else WorshipChrome.tr("حان الآن موعد أذان {label}", mapOf("label" to WorshipChrome.tr(prayerLabel)))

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
        // Which days: the first seven that can still call to a prayer. Not `take(7)` of the cache — that was the
        // 1st-7th of the month, all past from the 8th onward, which is the silence Ahmed reported on 21 December —
        // and no midnight boundary either: a day is chosen by whether it still has a prayer ahead of now, so a DST
        // change, a travel timezone or a provider row after midnight (Maghrib 24:03, which is the next calendar day)
        // can never cost a day. [PrayerCalendar.upcomingPrayerDays] stays the display rule, parity-tested against the
        // legacy UI, and is deliberately not used here.
        val window = days.sortedBy { it.dateKey }
            .filter { eg.rafeeq.app.worship.HighLatitude.dayUsable(it) }
            .filter { day -> hasFuturePrayer(day, zoneOfDay(day, zone), nowMillis) }
            .take(DAYS)
        window.forEachIndexed { di, day ->
            val dayZone = zoneOfDay(day, zone)
            PRAYERS.forEachIndexed { pi, (key, _) ->
                val mode = prefs.prayers[key] ?: "adhan"
                if (mode == "off") return@forEachIndexed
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

    /**
     * The zone a day's own rows are in, or the plan's zone when the stored one is not a real id: a stored timezone is
     * data, not a promise, and a bad id must never crash the whole replan.
     */
    /**
     * The next Fajr instant from the cached days, by the rules [plan] already applies: the first day that a high
     * latitude rule leaves usable and whose Fajr is still ahead. The Fajr alarm reads its time from here, so the
     * alarm and the prayer alarms can never be computed two different ways.
     *
     * Null when the cache holds no Fajr ahead of now: the caller schedules nothing rather than inventing a time.
     * The key is [FAJR_KEY] and not the literal "fajr": a day's timings are keyed "Fajr", the same key
     * [plan] and the widget read, and the lowercase spelling found nothing — which is how this line
     * first shipped, with a test that caught it.
     */
    fun nextFajrMillis(
        days: List<PrayerDay>, nowMillis: Long, zone: ZoneId = PrayerCalendar.EGYPT,
    ): Long? =
        days.sortedBy { it.dateKey }
            .filter { eg.rafeeq.app.worship.HighLatitude.dayUsable(it) }
            .mapNotNull { day ->
                PrayerCalendar.prayerInstant(day.dateKey, day.timings[FAJR_KEY], zoneOfDay(day, zone))
                    ?.toEpochMilli()
            }
            .firstOrNull { it > nowMillis }

    /** The timings key for Fajr, spelled exactly as a day's timings map spells it. */
    private val FAJR_KEY: String = PRAYERS[0].first

    private fun zoneOfDay(day: PrayerDay, fallback: ZoneId): ZoneId =
        day.timezone?.takeIf { it.isNotBlank() }?.let { runCatching { ZoneId.of(it) }.getOrNull() } ?: fallback

    /** True while at least one prayer of this day is still ahead: that is what earns the day a slot in the window. */
    private fun hasFuturePrayer(day: PrayerDay, dayZone: ZoneId, nowMillis: Long): Boolean =
        PRAYERS.any { (key, _) ->
            val at = PrayerCalendar.prayerInstant(day.dateKey, day.timings[key], dayZone)
            at != null && at.toEpochMilli() > nowMillis
        }

    private fun pending(
        ctx: Context, id: Int, title: String, channel: String, cancel: Boolean = false, body: String = "",
    ): PendingIntent {
        val i = Intent(ctx, NotifReceiver::class.java).putExtra("id", id).putExtra("title", title)
            .putExtra("channel", channel).putExtra("body", body)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(ctx, id, i, flags)
    }

    /**
     * The one line under a prayer alert. Friday's dhuhr gets the Friday line; every other prayer gets the sentence
     * the app has always carried («حافظ على صلاتك في وقتها — رفيق معاك في كل خطوة.»). Both are dictionary keys, so
     * they translate with the rest of the notification.
     */
    internal fun adviceLine(prayer: String, atMillis: Long): String {
        val friday = runCatching {
            java.time.Instant.ofEpochMilli(atMillis)
                .atZone(java.time.ZoneId.of("Africa/Cairo")).dayOfWeek == java.time.DayOfWeek.FRIDAY
        }.getOrDefault(false)
        // Prayers.KEYS spells it «Dhuhr»; a lowercase compare meant the Friday line never appeared at all.
        // Both lines are the web app's, not ours: the everyday one is the body its adhan notification carried
        // (web commit 037ec746, src/utils/adhanPlan.js:64), and the Friday one is from its DEFAULT_SMART_TEMPLATES
        // (src/utils/notificationPrefs.js:199-211). The sources are named here so nobody has to guess later.
        return if (friday && prayer.equals("dhuhr", ignoreCase = true)) WorshipChrome.tr("جمعة مباركة · متنساش سورة الكهف")
        else WorshipChrome.tr("حافظ على صلاتك في وقتها — رفيق معاك في كل خطوة.")
    }

    /** Schedules the plan, replacing whatever was there. Exact when the system allows it, otherwise inexact. */
    fun schedule(ctx: Context, planned: List<Planned>, prefs: NotifPrefs) {
        NotifChannels.ensure(ctx)
        cancelAll(ctx)
        var exact = 0
        var inexact = 0
        var adhanAlarms = 0
        var failed = 0
        for (p in planned) {
            // Skip, never throw (Gemini review, 24 Dec): `first {}` on an unknown key killed the whole schedule()
            // call after cancelAll() had already run - every alarm gone and nothing put back. A plan carrying a
            // prayer this build does not know now costs that one alarm, not all of them.
            val label = PRAYERS.firstOrNull { it.first == p.prayer }?.second ?: continue
            val channel = NotifChannels.adhanChannelId(p.prayer, p.silent, prefs.vibration)
            // Ahmed, 22 Dec: the alert carried only the prayer's name and nothing under it. The title is the full
            // sentence again, and one line of advice sits under it. Neither is written here — both are the words the
            // web app already ships, and the places they come from are named so the next reader can check them
            // instead of taking this comment's word:
            //
            // - The title is «حان الآن موعد أذان {label}» (WorshipChrome has the English of the same key), which is his own phrasing, quoted from his voice note of
            //   7 Dec («حان الآن موعد أذان الفجر، حان الآن موعد أذان الظهر»). The web repo pins it with
            //   `tests/adhanWordingIsHisPhrase.test.mjs`, which rejects «حان الآن وقت صلاة». It said «موعد صلاة» here
            //   until 24 Dec; that was our paraphrase of his sentence, not his sentence.
            // - The advice line «حافظ على صلاتك في وقتها — رفيق معاك في كل خطوة.» is the notification body the web
            //   app used (web commit 037ec746: src/utils/adhanPlan.js:64, src/utils/liveNotices.js:78,
            //   src/utils/notificationPrefs.js:567), still in the dictionary at src/utils/worshipI18n.js:557.
            // - The Friday line «جمعة مباركة · متنساش سورة الكهف» comes from the web's DEFAULT_SMART_TEMPLATES
            //   (src/utils/notificationPrefs.js:199-211), which is the only advice list that repo has.
            val title = adhanTitle(label)
            val body = adviceLine(p.prayer, p.atMillis)
            // One alarm per prayer: the recorded adhan replaces the plain one where available.
            val outcome = if (p.adhanRawName != null) {
                AdhanScheduler.scheduleOneResult(ctx, p, channel, title, body)
            } else {
                val pi = pending(ctx, p.id, title, channel, body = body)
                eg.rafeeq.app.core.AlarmPlan.setResult(ctx, p.atMillis, pi)
            }
            when (outcome) {
                eg.rafeeq.app.core.AlarmPlan.Outcome.EXACT -> exact++
                eg.rafeeq.app.core.AlarmPlan.Outcome.INEXACT -> inexact++
                eg.rafeeq.app.core.AlarmPlan.Outcome.FAILED -> failed++
            }
            if (p.adhanRawName != null && outcome != eg.rafeeq.app.core.AlarmPlan.Outcome.FAILED) adhanAlarms++
        }
        // One line the person can read in «تنبيهات الصلاة»: when the plan was last written, how many days it
        // covers and how many alarms it holds. Without it, a phone that scheduled nothing looks exactly like a
        // phone that is working, and the only way to find out was a prayer arriving in silence.
        AdhanScheduleStatus.record(ctx, exact + inexact, adhanAlarms, exact, inexact)
        // NotifReplan records this failure and leaves its guard open for a retry.
        if (failed > 0) throw PrayerAlarmsNotScheduled(failed)
    }
}

/**
 * A pass that could not set every prayer alarm, in words a person can read (review, 25 Dec). The old failure was
 * `check(failed == 0) { "$failed prayer alarms failed to schedule" }`, whose message went to «تنبيهات الصلاة»
 * as-is: an English sentence inside an Arabic line. The message here is the sentence the screen shows.
 */
class PrayerAlarmsNotScheduled(val failed: Int) :
    // The message is a fixed sentence so the English-coverage gate can find it in the dictionary; the exact
    // count is added where the sentence is shown, by ReplanSteps.displayReason.
    IllegalStateException("مقدرناش نضبط منبهات الصلاة.")
