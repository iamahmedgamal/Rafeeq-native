package eg.rafeeq.app.core

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/**
 * The phone maker's own background switch. Xiaomi, Huawei and Oppo phones keep a second gate beside Android's battery
 * exemption (autostart): with it closed, a reboot leaves the app with no prayer alarms, and Android's own battery
 * answer still reads "fine". The state of that gate cannot be read, so the app can only take the person to it.
 *
 * These screens are not public API and move between versions, so each brand has candidates tried in order, and the
 * app's own details page is the last one: it exists on every phone.
 */
object BackgroundSettings {
    /** Pure, tested: (package, activity) candidates for a manufacturer, best first. */
    fun candidates(manufacturer: String): List<Pair<String, String>> {
        val m = manufacturer.trim().lowercase()
        fun any(vararg names: String) = names.any { m.contains(it) }
        return when {
            any("xiaomi", "redmi", "poco") -> listOf(
                "com.miui.securitycenter" to "com.miui.permcenter.autostart.AutoStartManagementActivity",
            )
            any("samsung") -> listOf(
                "com.samsung.android.lool" to "com.samsung.android.sm.battery.ui.BatteryActivity",
                "com.samsung.android.lool" to "com.samsung.android.sm.ui.battery.BatteryActivity",
            )
            any("huawei", "honor") -> listOf(
                "com.huawei.systemmanager" to "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
                "com.hihonor.systemmanager" to "com.hihonor.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
            )
            any("oppo", "realme", "oneplus") -> listOf(
                "com.coloros.safecenter" to "com.coloros.safecenter.permission.startup.StartupAppListActivity",
                "com.coloros.safecenter" to "com.coloros.safecenter.startupapp.StartupAppListActivity",
            )
            else -> emptyList()
        }
    }

    /** True where the maker has an autostart gate that Android's battery answer says nothing about. */
    fun hasAutostartGate(manufacturer: String): Boolean =
        candidates(manufacturer).isNotEmpty() && !manufacturer.trim().lowercase().contains("samsung")

    fun open(ctx: Context, manufacturer: String) {
        val intents = candidates(manufacturer).map { (pkg, cls) -> Intent().setComponent(ComponentName(pkg, cls)) } +
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", ctx.packageName, null))
        for (i in intents) {
            // A maker's screen can be missing or not exported (SecurityException): the next candidate takes over.
            if (runCatching { ctx.startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess) return
        }
    }
}
