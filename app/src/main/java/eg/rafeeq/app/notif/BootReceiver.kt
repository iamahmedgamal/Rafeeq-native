package eg.rafeeq.app.notif

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import eg.rafeeq.app.storage.PrefsStore
import eg.rafeeq.app.worship.ui.PrayerRefresh
import kotlinx.coroutines.launch

/**
 * Alarms do not survive a reboot, and a clock or timezone change moves the wall clock under the ones that did: every
 * one of those arrivals rebuilds the window from the stored preferences and the cached calendar, through the single
 * writer in [NotifReplan]. Without the two time actions the app keeps firing at the old wall-clock moment after a
 * flight or a daylight-saving switch.
 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        val action = intent.action ?: return
        val reboot = action == Intent.ACTION_BOOT_COMPLETED || action == "android.intent.action.MY_PACKAGE_REPLACED"
        val clockChange = action == Intent.ACTION_TIMEZONE_CHANGED || action == Intent.ACTION_TIME_CHANGED
        if (!reboot && !clockChange) return
        try {
            val app = ctx.applicationContext ?: ctx
            val store = PrefsStore(app)
            // Rebuilding from a cache whose days have all passed schedules nothing, so a boot refreshes the month
            // first. goAsync gives the fetch the time a receiver otherwise does not have.
            val pending = goAsync()
            kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
                try {
                    PrayerRefresh.ensure(app, store)
                    NotifReplan.fromStore(app, store, System.currentTimeMillis(), force = clockChange)
                } catch (e: Exception) {
                } finally { pending.finish() }
            }
            ReplanWork.ensure(app)
            ReplanWork.now(app)
            // Exact trip reminders do not survive a reboot; the WorkManager nudge does, so a missed re-arm only
            // costs exactness, never the reminder itself. No stored trip = nothing to re-arm; never throws.
            eg.rafeeq.trains.TrainsAutomations.rearmExactReminderAfterBoot(app)
            // Daily reminders (khatma, service reminders) die with the reboot/update/clock change too, and their
            // repeat-after-fire chain cannot restart itself: re-arm every persisted one.
            eg.rafeeq.app.core.AndroidDailyNotifier.rearmAll(app)
        } catch (e: Exception) { }
    }
}
