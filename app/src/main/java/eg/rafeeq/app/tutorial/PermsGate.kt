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
    showWelcome: Boolean = false,
    inGuide: Boolean = false,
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
        batteryNote = PermsCopy.batteryNoteFor(android.os.Build.MANUFACTURER.orEmpty()),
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
        onClose = onClose,
        showWelcome = showWelcome,
        inGuide = inGuide
    )
}

/** First run: the screen replaces the app until it is finished or skipped, exactly as legacy's modal does. */
@Composable
fun PermsGateHost(services: AppServices, battery: BatteryExemption = NoBatteryExemption, content: @Composable () -> Unit) {
    var show by remember { mutableStateOf(PermsGate.shouldShow(services.store)) }
    if (!show) { content(); return }
    // The first run follows the same rule as the app behind it: no stored choice means «تلقائي», so the gate takes
    // the phone's answer and a light phone gets a light gate. It used to be forced dark on a fresh install, which
    // made the very first screen disagree with the app it opens into (main, 23 Dec: «شيل الفرض ده»). A saved
    // choice — light, dark or amoled — is used as it is, here as everywhere.
    val freshInstall = services.store.get("theme") == null
    val firstRunMode = eg.rafeeq.app.ui.theme.NightModes.normalise(services.store.get("theme"))
    val firstRunDark = eg.rafeeq.app.ui.theme.NightModes.isDark(firstRunMode, androidx.compose.foundation.isSystemInDarkTheme())
    // The system bars follow themes.xml (the phone), so on a light phone the
    // navigation bar stayed white under this dark screen while every other
    // screen's bar was dark. Paint both bars the app's night colour with
    // light icons for the first run, and restore the phone's own on exit.
    val activity = eg.rafeeq.app.ui.theme.LocalHostActivity.current
        ?: (androidx.compose.ui.platform.LocalContext.current as? android.app.Activity)
    androidx.compose.runtime.DisposableEffect(activity) {
        val window = activity?.window
        val prevStatus = window?.statusBarColor
        val prevNav = window?.navigationBarColor
        val prevVis = window?.decorView?.systemUiVisibility
        if (window != null && freshInstall && firstRunDark) {
            val night = android.graphics.Color.parseColor("#091D20")
            window.statusBarColor = night
            window.navigationBarColor = night
            @Suppress("DEPRECATION")
            window.decorView.systemUiVisibility = window.decorView.systemUiVisibility and
                android.view.View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR.inv() and
                (if (android.os.Build.VERSION.SDK_INT >= 26)
                    android.view.View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR.inv() else 0.inv())
        }
        onDispose {
            // Only undo what this effect actually did. The restore used to run unconditionally, so on any
            // launch with a saved mode (freshInstall false — the effect changed nothing) leaving this gate
            // wrote the XML theme's colour back over the bars: that value is captured before the app theme
            // composes, and it is the phone's, not the app's. Measured 20 Dec on 61-mushaf and 92-sheet-en:
            // a night screen under a paper strip with dark icons, with Theme.kt setting the night colour.
            if (window != null && freshInstall && firstRunDark) {
                if (prevStatus != null) window.statusBarColor = prevStatus
                if (prevNav != null) window.navigationBarColor = prevNav
                @Suppress("DEPRECATION")
                if (prevVis != null) window.decorView.systemUiVisibility = prevVis
            }
        }
    }
    // The guide (30 Dec 2026): city, then the sections that matter, then the permissions with their reasons. The
    // welcome copy moved onto the city screen, so the permissions screen opens straight on its rows. Not saved: a
    // guide closed half-way starts over at the city, which writes nothing until a choice is made.
    var step by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(0) }
    RafeeqTheme(mode = firstRunMode) {
        when (step) {
            0 -> FirstRunCity(services) { step = 1 }
            1 -> FirstRunSections(services) { step = 2 }
            else -> PermsScreen(services, battery, showWelcome = false, inGuide = true) { PermsGate.markDone(services.store); show = false }
        }
    }
}

