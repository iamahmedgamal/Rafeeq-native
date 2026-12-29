package eg.rafeeq.app.notif

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import eg.rafeeq.app.core.AndroidDailyNotifier
import eg.rafeeq.app.storage.PrefsStore
import eg.rafeeq.app.widget.PrayerWidgetPush
import eg.rafeeq.app.worship.KhatmaReminder
import eg.rafeeq.app.worship.ui.PrayerRefresh
import eg.rafeeq.app.worship.ui.WorshipCache

/**
 * The floor under the alarm window. Call sites can be missed - a force-stop, an OEM battery manager that eats alarms,
 * a week where the app is never opened - and every one of those leaves the phone silent. WorkManager's own store
 * survives a reboot and its scheduler retries, so this runs every six hours and puts back everything that has to
 * exist for the app to keep its promise: the prayer alarms, the widget's single chained alarm, and the khatma
 * reminder.
 */
class ReplanWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        val app = applicationContext
        val store = PrefsStore(app)
        return try {
            // Fresh times first: a cache whose days have all passed plans nothing, which is the quiet half of the
            // seven-day silence. PrayerRefresh only goes to the network when the cache no longer covers today.
            PrayerRefresh.ensure(app, store)
            // Forced: the whole point of this run is to rewrite the window whether or not it looks unchanged.
            NotifReplan.fromStore(app, store, System.currentTimeMillis(), force = true)
            // The widget arms exactly one alarm at a time and re-arms it when it fires. Redrawing re-arms it, so this
            // is what puts it back after a force-stop or a manager that dropped it.
            PrayerWidgetPush.refresh(app)
            // A reminder set once keeps going: the time is in the store, so it is re-armed here even if the alarm
            // that would have re-armed itself never fired.
            // Every persisted daily reminder, not only the khatma one below (which stays as the fallback for an
            // install whose reminder was armed before persistence existed).
            eg.rafeeq.app.core.AndroidDailyNotifier.rearmAll(app)
            val remind = WorshipCache.khatmaRemind(store)
            if (remind.isNotEmpty()) {
                val at = KhatmaReminder.parse(remind)
                if (at != null) {
                    AndroidDailyNotifier(app).scheduleDaily(KhatmaReminder.NOTIF_ID, at.hour, at.minute, KhatmaReminder.TITLE, KhatmaReminder.BODY)
                }
            }
            // Goals carry their own reminders now, on this same daily-alarm path: re-arm the ones still open and
            // cancel the ones that were finished or switched off while the app was closed.
            val goals = eg.rafeeq.app.goals.GoalsStore.read(
                store.get(eg.rafeeq.app.goals.GoalsStore.KEY),
                store.get(eg.rafeeq.app.goals.GoalsStore.DELETED_KEY),
            )
            eg.rafeeq.app.goals.GoalReminders.sync(store, goals, AndroidDailyNotifier(app))
            // Vault expiry reminders are one-off alarms: a reboot clears them, so they come back from their registry.
            eg.rafeeq.app.vault.VaultExpiryReminders.rearm(store, AndroidDailyNotifier(app))
            Result.success()
        } catch (e: Exception) {
            Result.retry()
        }
    }
}
