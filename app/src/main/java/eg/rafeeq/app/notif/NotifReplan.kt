package eg.rafeeq.app.notif

import android.content.Context
import eg.rafeeq.app.profile.AdhanSounds
import eg.rafeeq.app.profile.NotifPrefs
import eg.rafeeq.app.profile.NotifPrefsStore
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.worship.ui.WorshipCache
import java.time.ZonedDateTime

/**
 * The one writer of the alarm window. [PrayerScheduler] and [AdviceScheduler] only turn a plan into alarms; this
 * rebuilds the plan from the stored preferences and the cached calendar, and every reason to rebuild ends here:
 *
 *  - boot and app update, and a clock or timezone change (BootReceiver);
 *  - app launch AND every resume (MainActivity), because the window is seven days long and an app that stays in
 *    memory for ten days never rebuilds it: the window runs out and the phone goes quiet with nothing said;
 *  - a successful calendar refresh (WorshipScreen and the home screen), the only moment there are real fresh days
 *    to plan from;
 *  - the user changing a notification setting (ProfileLane), forced, because the plan can look identical.
 *    The recorded-adhan choice is a notification setting in this sense too: changing it forces a rebuild,
 *    or the new recording would only take effect at the next launch or boot.
 *
 * Nothing in one pass is allowed to be silent: the prayer alarms are set before the advice reminders are attempted,
 * each half's failure is recorded through [AdhanScheduleStatus] (the line «تنبيهات الصلاة» shows), and a pass that
 * throws on the way in records why instead of vanishing into the caller's empty catch.
 *
 * The adhan choice rides this same rebuild: [run] loads it from its own key (`rfq_adhan_sound_v1`) and hands
 * it to [PrayerScheduler.plan] with the raw-resource lookup, so the adhan alarms are rebuilt by every trigger
 * above — boot included — with no second scheduler to keep in step.
 * Runs are serialised on one lock, so a cancel from one caller can never land between the cancel and the sets of
 * another, and [ReplanGuard] drops a run that would set exactly what is already set.
 */
object NotifReplan {
    private val lock = Any()
    private var lastRunMillis = 0L
    private var lastKey = ""

    /** Returns true when the alarms were actually rewritten. */
    fun run(ctx: Context, store: KeyValueStore, prefs: NotifPrefs, nowMillis: Long, force: Boolean = false): Boolean =
        try {
            pass(ctx, store, prefs, nowMillis, force)
        } catch (e: Exception) {
            // A pass that cannot even be built (an unreadable store, a preference shape this build does not know)
            // used to disappear into the caller's empty catch. It says so now, where a person can read it.
            AdhanScheduleStatus.recordFailure(ctx, ReplanSteps.displayReason(e))
            false
        }

    private fun pass(ctx: Context, store: KeyValueStore, prefs: NotifPrefs, nowMillis: Long, force: Boolean): Boolean {
        synchronized(lock) {
            val days = WorshipCache.calendar(store).ifEmpty { listOfNotNull(WorshipCache.snapshot(store)) }
            // No cached day means there is nothing truthful to schedule. Whatever is already set stays set: an empty
            // cache is not a reason to cancel alarms the user is relying on.
            if (days.isEmpty()) {
                ScheduleState.save(store, ScheduleState.S.NO_DAYS)
                AdhanScheduleStatus.recordFailure(ctx, "NO_DAYS")
                return false
            }
            // The recorded-adhan choice lives under its own key on purpose; it is read here, at the one place
            // that rebuilds the window, so a changed choice is a changed plan on the next run. The lookup is the
            // picker's rule (a recording listed but not bundled is not offered — and not scheduled either).
            val adhanChoice = AdhanSounds.loadChoice(store)
            val rawExists: (String) -> Boolean = { name -> AdhanAudioStore.isAvailable(ctx, name) }
            val prayers = PrayerScheduler.plan(days, prefs, nowMillis, adhanChoice = adhanChoice, rawExists = rawExists)
            // Never cancel what cannot be replaced. An empty plan means nothing is ahead (a cache that went stale, a
            // clock that jumped, a month that has not been fetched yet) — and cancelling the alarms already armed is
            // exactly the silence this pass exists to prevent, with no way back until some later pass succeeds. Only
            // an empty plan the person asked for — every prayer switched off — is allowed to cancel.
            // Read before the state, which now needs it (the order guard caught this): one answer, used by both.
            val allOff = prefs.prayers.isNotEmpty() && prefs.prayers.values.all { it == "off" }
            // A plan with nothing in the future is a failure to schedule, not a success with an empty list: it cancels
            // the old alarms and sets none, so the state is recorded and the notification settings say it out loud.
            // All five off is the person's own choice, not a scheduling failure (main, 25 Dec): it gets its own state
            // so the settings screen can say «متوقف لأنك قافله» instead of «مش متظبطة». It is the same `allOff` the
            // plan below already uses - one answer, not two.
            val state = ScheduleState.of(days.size, prayers.size, allOff)
            ScheduleState.save(store, state)
            val advicePlan = runCatching {
                val todayKey = java.time.LocalDate.now().toString()
                AdviceScheduler.plan(SmartTemplates.anchored(SmartTemplates.DEFAULT, days.firstOrNull { it.dateKey == todayKey }), prefs, NotifPrefsStore.advicePolicy(store), ZonedDateTime.now())
            }
            val advice = advicePlan.getOrElse { emptyList() }
            val key = ReplanGuard.key(
                prayers.map { it.id to it.atMillis }, advice.map { it.id to it.atMillis },
                extra = prayers.joinToString(",") { "${it.silent}:${it.adhanRawName ?: ""}" } + "|" +
                    advice.joinToString(",") { "${it.silent}" } + "|" + prefs.vibration + "|" + prefs.appTone,
            )
            if (!ReplanGuard.shouldRun(nowMillis, lastRunMillis, key, lastKey, force)) return false
            val canSchedule = ReplanSteps.canSchedule(prayers.size, allOff)
            // The prayer alarms first, and on their own: this is the promise the app makes five times a day, and
            // nothing below it is allowed to take it down. Before this, the advice plan was built here, and one
            // exception in it aborted the pass before a single alarm was set — for a week, silently.
            val prayerAttempt = if (canSchedule) ReplanSteps.attempt { PrayerScheduler.schedule(ctx, prayers, prefs) }
                else ReplanSteps.Attempt(Unit, "")
            val prayerFailure = prayerAttempt.failure
            val adviceFailure = advicePlan.fold(
                onSuccess = { list -> ReplanSteps.run { AdviceScheduler.schedule(ctx, list, prefs) } },
                onFailure = { ReplanSteps.reason(it) },
            )
            // «تنبيهات الصلاة» reads this: a prayer pass that failed says why, instead of looking like a phone that is
            // working. A failure in the ADVICE half is logged and never written here: a reminder that could not be
            // planned must not make a prayer schedule that is working look broken.
            if (prayerFailure.isNotEmpty()) AdhanScheduleStatus.recordFailure(ctx, prayerAttempt.display)
            else if (!canSchedule && !allOff) AdhanScheduleStatus.recordFailure(ctx, "NO_FUTURE")
            if (adviceFailure.isNotEmpty()) android.util.Log.w("RafeeqNotif", "advice plan failed: $adviceFailure")
            // The Fajr alarm rides this same rebuild (28 Dec): every reason to rebuild the prayer window - boot,
            // launch, a resume, a calendar refresh, a settings change, the six-hourly top-up - is a reason to
            // re-arm the Fajr alarm from the same days, so there is no second scheduler to fall out of step.
            eg.rafeeq.app.dawn.DawnScheduler.replan(ctx, days, nowMillis)
            val scheduled = canSchedule && prayerFailure.isEmpty()
            // A pass that failed, or that had nothing to set, leaves the guard alone: the next caller (a resume, the
            // home refresh that just fetched a new month) must be allowed to retry at once instead of being told
            // "same plan, skip" for a minute.
            if (scheduled) {
                lastRunMillis = nowMillis
                lastKey = key
            }
            return scheduled && state == ScheduleState.S.SCHEDULED
        }
    }

    /** The same run for a caller that has no preferences in hand: receivers and app launch. */
    fun fromStore(ctx: Context, store: KeyValueStore, nowMillis: Long = System.currentTimeMillis(), force: Boolean = false): Boolean =
        run(ctx, store, NotifPrefsStore.get(store), nowMillis, force)
}
