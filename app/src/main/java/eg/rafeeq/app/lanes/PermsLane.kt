package eg.rafeeq.app.lanes

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import eg.rafeeq.app.core.AndroidBatteryExemption
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.LaneEntry
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.tutorial.PermsScreen

/** The «أذونات التطبيق» row in «حسابي» reopens the first-run screen (App.jsx:549). Same screen, same answers. */
object PermsLane : LaneEntry {
    override val tabId = "perms"
    @Composable override fun Content(services: AppServices, nav: Nav, route: String?) {
        val ctx = LocalContext.current
        PermsScreen(services, AndroidBatteryExemption(ctx)) { nav.back() }
    }
}
