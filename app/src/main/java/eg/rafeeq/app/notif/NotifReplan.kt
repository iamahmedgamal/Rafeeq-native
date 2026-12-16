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
 *  - app launch (MainActivity), because the window is seven days long and a user who never reboots and never edits a
 *    setting would otherwise hear nothing after the seventh day;
 *  - a successful calendar refresh (WorshipScreen), the only moment there are real fresh days to plan from;
 *  - the user changing a notification setting (ProfileLane), forced, because the plan can look identical.
 *    The recorded-adhan choice is a notification setting in this sense too: changing it forces a rebuild,
 *    or the new recording would only take effect at the next launch or boot.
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
    fun run(ctx: Context, store: KeyValueStore, prefs: NotifPrefs, nowMillis: Long, force: Boolean = false): Boolean {
        synchronized(lock) {
            val days = WorshipCache.calendar(store).ifEmpty { listOfNotNull(WorshipCache.snapshot(store)) }
            // No cached day means there is nothing truthful to schedule. Whatever is already set stays set: an empty
            // cache is not a reason to cancel alarms the user is relying on.
            if (days.isEmpty()) { ScheduleState.save(store, ScheduleState.S.NO_DAYS); return false }
            // The recorded-adhan choice lives under its own key on purpose; it is read here, at the one place
            // that rebuilds the window, so a changed choice is a changed plan on the next run. The lookup is the
            // picker's rule (a recording listed but not bundled is not offered — and not scheduled either).
            val adhanChoice = AdhanSounds.loadChoice(store)
            val rawExists: (String) -> Boolean = { name -> AdhanAudioStore.isAvailable(ctx, name) }
            val prayers = PrayerScheduler.plan(days, prefs, nowMillis, adhanChoice = adhanChoice, rawExists = rawExists)
            // A plan with nothing in the future is a failure to schedule, not a success with an empty list: it cancels
            // the old alarms and sets none, so the state is recorded and the notification settings say it out loud.
            val state = ScheduleState.of(days.size, prayers.size)
            ScheduleState.save(store, state)
            val advice = AdviceScheduler.plan(SmartTemplates.DEFAULT, prefs, NotifPrefsStore.advicePolicy(store), ZonedDateTime.now())
            val key = ReplanGuard.key(
                prayers.map { it.id to it.atMillis }, advice.map { it.id to it.atMillis },
                extra = prayers.joinToString(",") { "${it.silent}:${it.adhanRawName ?: ""}" } + "|" +
                    advice.joinToString(",") { "${it.silent}" } + "|" + prefs.vibration + "|" + prefs.appTone,
            )
            if (!ReplanGuard.shouldRun(nowMillis, lastRunMillis, key, lastKey, force)) return false
            PrayerScheduler.schedule(ctx, prayers, prefs)
            AdviceScheduler.schedule(ctx, advice, prefs)
            lastRunMillis = nowMillis
            lastKey = key
            return state == ScheduleState.S.SCHEDULED
        }
    }

    /** The same run for a caller that has no preferences in hand: receivers and app launch. */
    fun fromStore(ctx: Context, store: KeyValueStore, nowMillis: Long = System.currentTimeMillis(), force: Boolean = false): Boolean =
        run(ctx, store, NotifPrefsStore.get(store), nowMillis, force)
}
