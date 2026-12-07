package eg.rafeeq.app.core

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build

/**
 * Exact alarms are a permission this app never asked for. targetSdk 34 on Android 14+ does not grant
 * SCHEDULE_EXACT_ALARM, so setExactAndAllowWhileIdle throws, the throw is swallowed by the caller's catch, and every
 * prayer alarm silently becomes an inexact one that the system may deliver minutes late. For a prayer app a late
 * adhan is the failure people blame on the app, and until now they could not fix it from inside it.
 */
object ExactAlarms {
    /** True when this app may set exact alarms right now. Below Android 12 there is no such switch. */
    fun granted(ctx: Context): Boolean =
        if (Build.VERSION.SDK_INT < 31) true
        else (ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager)?.canScheduleExactAlarms() ?: false

    /** The system screen that grants it, or null where the platform has none. */
    fun requestIntent(ctx: Context): Intent? =
        if (Build.VERSION.SDK_INT < 31) null
        else Intent(android.provider.Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:" + ctx.packageName))

    fun open(ctx: Context): Boolean {
        val i = requestIntent(ctx) ?: return false
        return try {
            ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: Exception) { false }
    }
}

/**
 * One place that sets an alarm, so all four schedulers make the same decision instead of three making it and one
 * assuming it. Exact when the platform allows it, inexact otherwise, and never a silent throw.
 */
object AlarmPlan {
    /** Returns true when the alarm was set exactly. */
    fun set(ctx: Context, atMillis: Long, pi: PendingIntent): Boolean {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        val exact = ExactAlarms.granted(ctx)
        return try {
            if (exact) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
            else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
            exact
        } catch (e: SecurityException) {
            // The grant can be withdrawn between the check and the call; the alarm still has to exist.
            try { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi); false } catch (e2: Exception) { false }
        }
    }
}
