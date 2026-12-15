package eg.rafeeq.app.tutorial

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.core.BatteryExemption
import eg.rafeeq.app.core.NoBatteryExemption
import eg.rafeeq.app.core.PermState
import eg.rafeeq.app.storage.KeyValueStore
import eg.rafeeq.app.ui.theme.RafeeqTheme
import kotlinx.coroutines.launch

/**
 * Legacy shows the permissions screen once, gated on localStorage `rfq_perms_done` (App.jsx:1017). Same flag here, so
 * a device that already finished the screen does not see it again, and «حسابي» can reopen it at any time.
 */
object PermsGate {
    const val KEY = "rfq_perms_done"

    fun shouldShow(store: KeyValueStore): Boolean = store.get(KEY) != "1"

    fun markDone(store: KeyValueStore) { store.set(KEY, "1") }
}

/**
 * The screen with the real state behind it: the two permission answers, the battery answer when the platform can give
 * one, and legacy's rule that a refused permission opens settings instead of asking Android a second time.
 */
@Composable
fun PermsScreen(
    services: AppServices,
    battery: BatteryExemption = NoBatteryExemption,
    onClose: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var loc by remember { mutableStateOf(services.location.state) }
    var notif by remember { mutableStateOf(services.notifPermission.state) }
    var busyLoc by remember { mutableStateOf(false) }
    var busyNotif by remember { mutableStateOf(false) }
    var batteryOk by remember { mutableStateOf(battery.exempt()) }
    val exactCtx = androidx.compose.ui.platform.LocalContext.current
    var exactOk by remember { mutableStateOf(eg.rafeeq.app.core.ExactAlarms.granted(exactCtx)) }
    // Every one of these four answers is changed in the system settings, which means leaving this window and
    // coming back to it. Read once with remember, the battery row kept stating the answer from before the trip
    // until the screen was closed and reopened. Coming back is the window regaining focus, so that is the hook.
    val windowView = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(windowView) {
        val onFocus = android.view.ViewTreeObserver.OnWindowFocusChangeListener { focused ->
            if (focused) {
                loc = services.location.state
                notif = services.notifPermission.state
                batteryOk = battery.exempt()
                exactOk = eg.rafeeq.app.core.ExactAlarms.granted(exactCtx)
            }
        }
        windowView.viewTreeObserver.addOnWindowFocusChangeListener(onFocus)
        onDispose { windowView.viewTreeObserver.removeOnWindowFocusChangeListener(onFocus) }
    }

    FirstRunPermissions(
        loc = loc, notif = notif, batteryOk = batteryOk,
        busyLocation = busyLoc, busyNotif = busyNotif,
        onAskLocation = {
            scope.launch {
                busyLoc = true
                try {
                    if (loc == PermState.DENIED) services.appSettings.openLocationSettings()
                    else { services.location.requestPermission(); loc = services.location.state }
                } finally { busyLoc = false }
            }
        },
        onAskNotifications = {
            scope.launch {
                busyNotif = true
                try {
                    if (notif == PermState.DENIED) services.appSettings.openNotificationSettings()
                    else { services.notifPermission.request(); notif = services.notifPermission.state }
                } finally { busyNotif = false }
            }
        },
        onOpenSettings = { services.appSettings.openLocationSettings() }, // app-details page: where the battery switch actually is
        exactOk = exactOk,
        onAskExact = { eg.rafeeq.app.core.ExactAlarms.open(exactCtx) },
        onClose = onClose
    )
}

/** First run: the screen replaces the app until it is finished or skipped, exactly as legacy's modal does. */
@Composable
fun PermsGateHost(services: AppServices, battery: BatteryExemption = NoBatteryExemption, content: @Composable () -> Unit) {
    var show by remember { mutableStateOf(PermsGate.shouldShow(services.store)) }
    if (!show) { content(); return }
    // First impression is dark like the rest of the app (Ahmed, 2026-12-15): on a fresh install there is no
    // stored mode yet, so following the phone rendered this screen white on a light phone while the app
    // behind it was dark. Only the first run is forced; reopening from «حسابي» keeps the user's own mode.
    RafeeqTheme(forceDark = true) {
        PermsScreen(services, battery) { PermsGate.markDone(services.store); show = false }
    }
}

