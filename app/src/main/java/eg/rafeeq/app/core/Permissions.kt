package eg.rafeeq.app.core

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings

/**
 * Whether a runtime permission is granted, refused, or simply not asked yet. The prayer card shows a
 * different sentence for "refused" than for "not granted yet", so the screens need the three-way answer
 * rather than a boolean.
 */
enum class PermState { UNKNOWN, GRANTED, DENIED }

/** Opens this app's own settings pages. Native only: the legacy browser wording has no meaning here. */
interface AppSettingsOpener {
    fun openNotificationSettings()
    fun openLocationSettings()
}

object NoAppSettings : AppSettingsOpener {
    override fun openNotificationSettings() {}
    override fun openLocationSettings() {}
}

class AndroidAppSettings(private val ctx: Context) : AppSettingsOpener {
    override fun openNotificationSettings() {
        val intent = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, ctx.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(intent) }.onFailure { fallback() }
    }

    override fun openLocationSettings() {
        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS)
            .setData(Uri.fromParts("package", ctx.packageName, null))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        runCatching { ctx.startActivity(intent) }.onFailure { fallback() }
    }

    private fun fallback() {
        runCatching {
            ctx.startActivity(Intent(Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }
}

/** Notification permission as the prayer card sees it: refused is what earns the amber panel. */
interface NotifPermission {
    val state: PermState
    /** Asks the system and answers with the real outcome; suspends while the prompt is on screen. */
    suspend fun request(): Boolean
}

object UnknownNotifPermission : NotifPermission {
    override val state = PermState.UNKNOWN
    override suspend fun request() = false
}

class FixedNotifPermission(override val state: PermState, private val grantOnRequest: Boolean = false) : NotifPermission {
    override suspend fun request() = grantOnRequest
}

/** Reads the real notification state (channel setting plus the runtime permission on 33+). */
class AndroidNotifPermission(private val ctx: Context, private val askUser: (suspend () -> Boolean)? = null) : NotifPermission {
    // Remembered on disk, not in a field (reviewer, 24 Dec): a refusal that lived in memory only was gone after a
    // restart, so the state went back to UNKNOWN and the tutorial, the permission panels and the gate all asked
    // again as if the person had never answered.
    private val prefs = ctx.applicationContext.getSharedPreferences("rafeeq_local", Context.MODE_PRIVATE)
    private var refused: Boolean
        get() = prefs.getBoolean(REFUSED_KEY, false)
        set(value) { prefs.edit().putBoolean(REFUSED_KEY, value).apply() }

    override val state: PermState get() = when {
        allowed() -> PermState.GRANTED
        refused -> PermState.DENIED
        else -> PermState.UNKNOWN
    }

    override suspend fun request(): Boolean {
        val ok = allowed() || (askUser?.invoke() ?: false)
        if (!ok) refused = true
        return ok
    }

    private companion object { const val REFUSED_KEY = "rfq_notif_refused" }

    private fun allowed(): Boolean {
        val nm = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager ?: return false
        if (!nm.areNotificationsEnabled()) return false
        return android.os.Build.VERSION.SDK_INT < 33 ||
            ctx.checkSelfPermission("android.permission.POST_NOTIFICATIONS") == android.content.pm.PackageManager.PERMISSION_GRANTED
    }
}
