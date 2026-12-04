package eg.rafeeq.app.lanes

import androidx.compose.runtime.Composable
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.LaneEntry
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.ui.kit.StubScreen

/** Lane D. Owned by that lane only. Replace the body of Content; keep the object name and tabId. */
object EmergencyLane : LaneEntry {
    override val tabId = "emergency"
    @Composable override fun Content(services: AppServices, nav: Nav, route: String?) {
        StubScreen(tabId, nav) // STUB: not built yet
    }
    override fun hidesAskFab(route: String?) = true // legacy hides the Ask button here
}
