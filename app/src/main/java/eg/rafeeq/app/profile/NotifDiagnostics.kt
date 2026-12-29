package eg.rafeeq.app.profile

import android.app.AlarmManager
import android.content.Context
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat

/**
 * Pure notification-delivery diagnostic model + Android reader for Adhan & reminder reliability
 * (permissions, exact alarms, battery optimization, and OEM background-kill guidance for Samsung/Xiaomi/etc.).
 */
object NotifDiagnostics {
    data class Snapshot(
        val notificationsEnabled: Boolean,
        val exactAlarmAllowed: Boolean,
        val ignoringBatteryOptimizations: Boolean,
        val manufacturer: String,
    ) {
        val allHealthy: Boolean
            get() = notificationsEnabled && exactAlarmAllowed && ignoringBatteryOptimizations
    }

    data class CheckItem(val titleKey: String, val ok: Boolean)

    fun checks(s: Snapshot): List<CheckItem> = listOf(
        CheckItem("إذن الإشعارات", s.notificationsEnabled),
        CheckItem("دقة مواعيد الأذان (المنبه الدقيق)", s.exactAlarmAllowed),
        CheckItem("استثناء من توفير البطارية", s.ignoringBatteryOptimizations),
    )

    fun oemGuidanceKey(manufacturer: String): String {
        val m = manufacturer.trim().lowercase()
        return when {
            m.contains("samsung") ->
                "في سامسونج: افتح البطارية ← حدود الاستخدام في الخلفية ← تأكد إن «رفيق» مش في التطبيقات النائمة."
            m.contains("xiaomi") || m.contains("redmi") || m.contains("poco") ->
                "في شاومي: فعّل التشغيل التلقائي (Autostart) لرفيق واختر «بدون قيود» في توفير البطارية."
            m.contains("huawei") || m.contains("honor") ->
                "في هواوي/هونر: من إعدادات البطارية ← تشغيل التطبيق ← حوّل رفيق إلى «إدارة يدوية»."
            m.contains("oppo") || m.contains("realme") || m.contains("oneplus") ->
                "في أوبو/ريلمي/ون بلس: اسمح بالتشغيل في الخلفية من إعدادات بطارية التطبيق."
            else ->
                "لو الأذان بيتأخر والشاشة مقفولة، اختار «غير مقيّد» لرفيق من إعدادات البطارية."
        }
    }

    fun readDevice(context: Context): Snapshot {
        val notifOk = runCatching { NotificationManagerCompat.from(context).areNotificationsEnabled() }.getOrDefault(true)
        val exactOk = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            runCatching {
                val am = context.getSystemService(Context.ALARM_SERVICE) as? AlarmManager
                am?.canScheduleExactAlarms() ?: true
            }.getOrDefault(true)
        } else true
        val batteryOk = runCatching {
            val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager
            pm?.isIgnoringBatteryOptimizations(context.packageName) ?: false
        }.getOrDefault(false)
        return Snapshot(notifOk, exactOk, batteryOk, Build.MANUFACTURER.orEmpty())
    }
}
