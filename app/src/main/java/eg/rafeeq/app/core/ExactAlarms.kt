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
    /**
     * القرار النقي (خطة الإثبات، ٢١ ديسمبر): لو الإذن موجود نجرب الدقيق، ولو رمى أو الإذن مش موجود
     * بنحط غير دقيق — **المنبه لازم يتعمل في كل الحالات**. بيرجّع true بس لما اتحط دقيق.
     */
    fun set(sink: AlarmSink, granted: Boolean, atMillis: Long): Boolean {
        if (granted) {
            try {
                sink.exact(atMillis)
                return true
            } catch (e: SecurityException) {
                // The grant can be withdrawn between the check and the call; the alarm still has to exist.
            }
        }
        return try {
            sink.inexact(atMillis)
            false
        } catch (e: Exception) {
            false
        }
    }

    /** Returns true when the alarm was set exactly. */
    fun set(ctx: Context, atMillis: Long, pi: PendingIntent): Boolean {
        val am = ctx.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return false
        val sink = object : AlarmSink {
            override fun exact(atMillis: Long) {
                am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
            }

            override fun inexact(atMillis: Long) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, atMillis, pi)
            }
        }
        return set(sink, ExactAlarms.granted(ctx), atMillis)
    }
}
