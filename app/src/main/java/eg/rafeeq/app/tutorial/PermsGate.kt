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
    val batteryOk = remember { battery.exempt() }
    val exactCtx = androidx.compose.ui.platform.LocalContext.current
    val exactOk = remember { eg.rafeeq.app.core.ExactAlarms.granted(exactCtx) }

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
        onOpenSettings = { services.appSettings.openNotificationSettings() },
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
    PermsScreen(services, battery) { PermsGate.markDone(services.store); show = false }
}
