package eg.rafeeq.app.notif

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import eg.rafeeq.app.profile.NotifPrefsStore
import eg.rafeeq.app.storage.PrefsStore
import eg.rafeeq.app.worship.ui.WorshipCache

/** Alarms do not survive a reboot: rebuild the prayer schedule from the stored preferences and cached calendar. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (intent.action != Intent.ACTION_BOOT_COMPLETED && intent.action != "android.intent.action.MY_PACKAGE_REPLACED") return
        try {
            val store = PrefsStore(ctx)
            val prefs = NotifPrefsStore.get(store)
            val days = WorshipCache.calendar(store).ifEmpty { listOfNotNull(WorshipCache.snapshot(store)) }
            if (days.isNotEmpty()) PrayerScheduler.schedule(ctx, PrayerScheduler.plan(days, prefs, System.currentTimeMillis()), prefs)
        } catch (e: Exception) { }
    }
}
