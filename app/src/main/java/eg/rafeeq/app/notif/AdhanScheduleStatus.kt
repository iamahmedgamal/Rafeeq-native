package eg.rafeeq.app.notif

import android.content.Context
import eg.rafeeq.app.i18n.WorshipChrome

/**
 * What the last scheduling pass actually wrote, in one line a person can read.
 *
 * The app scheduled prayer alarms in silence and failed in silence: a phone where the plan was empty and a
 * phone where everything was set looked the same, and the only way to find out was a prayer arriving with no
 * sound. [record] is called at the end of every pass and [line] is what «تنبيهات الصلاة» shows, so the state
 * is visible instead of being discovered by absence.
 */
object AdhanScheduleStatus {
    private const val FILE = "rfq_adhan_schedule_status"
    private const val K_AT = "at"
    private const val K_TOTAL = "total"
    private const val K_ADHAN = "adhan"
    private const val K_EXACT = "exact"
    private const val K_INEXACT = "inexact"
    private const val K_ERROR = "error"

    fun record(ctx: Context, total: Int, adhanAlarms: Int, exact: Int, inexact: Int, error: String = "") {
        runCatching {
            ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
                .putLong(K_AT, System.currentTimeMillis())
                .putInt(K_TOTAL, total).putInt(K_ADHAN, adhanAlarms)
                .putInt(K_EXACT, exact).putInt(K_INEXACT, inexact)
                .putString(K_ERROR, error)
                .apply()
        }
    }

    fun recordFailure(ctx: Context, error: String) {
        runCatching {
            ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE).edit()
                .putLong(K_AT, System.currentTimeMillis())
                .putString(K_ERROR, error)
                .apply()
        }
    }

    /** «آخر جدولة: ٢٣:٤٠ — ٢١ منبه، ٧ أيام» or «الجدولة فشلت: …» — empty when nothing was ever written. */
    /**
     * Any stored failure in words a person can read (review, 25 Dec). The settings line printed the raw string
     * the scheduling pass produced, so it could read «الجدولة فشلت: IllegalStateException: 1 prayer alarms
     * failed to schedule» or «الجدولة فشلت: NO_FUTURE» - a class name, an English sentence or an internal code
     * inside an Arabic line. This is the one place that turns all of them into Arabic; a failure that is
     * already Arabic (a sentence this app wrote) passes through untouched.
     */
    fun failureText(raw: String): String {
        val code = raw.trim()
        if (code.isEmpty()) return ""
        return when {
            code.startsWith("post") -> WorshipChrome.tr("الإشعار مش راضي يظهر — راجع إذن الإشعارات.")
            code == "NO_FUTURE" -> WorshipChrome.tr("مفيش أيام جاية متاحة للجدولة.")
            code == "NO_DAYS" -> WorshipChrome.tr("مفيش أيام محسوبة للجدولة.")
            code.any { it in '\u0600'..'\u06FF' } -> code
            else -> WorshipChrome.tr("حصل خطأ غير متوقع في جدولة التنبيهات.")
        }
    }

    fun line(ctx: Context): String = runCatching {
        val p = ctx.getSharedPreferences(FILE, Context.MODE_PRIVATE)
        val at = p.getLong(K_AT, 0L)
        if (at <= 0L) return ""
        val error = p.getString(K_ERROR, "").orEmpty()
        if (error.isNotBlank()) {
            return WorshipChrome.tr("الجدولة ما اشتغلتش: {reason}", mapOf("reason" to failureText(error)))
        }
        val t = java.time.Instant.ofEpochMilli(at).atZone(java.time.ZoneId.systemDefault())
        val clock = "%d:%02d".format(t.hour, t.minute)
        val total = p.getInt(K_TOTAL, 0)
        val adhanAlarms = p.getInt(K_ADHAN, 0)
        val inexact = p.getInt(K_INEXACT, 0)
        val days = if (total > 0) (total / 5).coerceAtLeast(1) else 0
        WorshipChrome.tr(
            "آخر جدولة: {time} — {count} منبه، {days} يوم، والأذان المسجّل على {adhan} منهم.",
            mapOf(
                "time" to clock, "count" to total.toString(), "days" to days.toString(),
                "adhan" to adhanAlarms.toString(),
            ),
        ) + if (inexact > 0) " " + WorshipChrome.tr("({n} منهم مش دقيقين لأن إذن المنبهات الدقيقة مرفوض.)", mapOf("n" to inexact.toString())) else ""
    }.getOrDefault("")
}
