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
/** النداءين اللي المنبه محتاجهم، من غير `AlarmManager` — عشان القرار يبقى قابل للاختبار. */
interface AlarmSink {
    /** May throw [SecurityException] when the exact-alarm grant was withdrawn. */
    fun exact(atMillis: Long)
    fun inexact(atMillis: Long)
}

object AlarmPlan {
    enum class Outcome { EXACT, INEXACT, FAILED }

    /** A successful inexact alarm is not the same thing as a rejected alarm. */
    fun setResult(sink: AlarmSink, granted: Boolean, atMillis: Long): Outcome {
        if (granted) {
            try {
                sink.exact(atMillis)
                return Outcome.EXACT
            } catch (_: Exception) {
                // The grant or platform can refuse an exact alarm. Still try the fallback.
            }
        }
        return try {
            sink.inexact(atMillis)
            Outcome.INEXACT
        } catch (_: Exception) {
            Outcome.FAILED
        }
    }

    /** Compatibility for callers that only want to know whether an alarm is exact. */
    fun set(sink: AlarmSink, granted: Boolean, atMillis: Long): Boolean =
        setResult(sink, granted, atMillis) == Outcome.EXACT

    fun setResult(ctx: Context, atMillis: Long, pi: PendingIntent): Outcome {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return Outcome.FAILED
        val sink = object : AlarmSink {
            override fun exact(atMillis: Long) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
            }

            override fun inexact(atMillis: Long) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
            }
        }
        return setResult(sink, ExactAlarms.granted(ctx), atMillis)
    }

    fun set(ctx: Context, atMillis: Long, pi: PendingIntent): Boolean =
        setResult(ctx, atMillis, pi) == Outcome.EXACT
}
