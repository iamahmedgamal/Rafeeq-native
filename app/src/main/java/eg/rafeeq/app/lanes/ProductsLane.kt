package eg.rafeeq.app.lanes

import androidx.compose.runtime.Composable
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.LaneEntry
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.ui.kit.StubScreen

/** Lane F. Owned by that lane only. Replace the body of Content; keep the object name and tabId. */
object ProductsLane : LaneEntry {
    override val tabId = "products"
    @Composable override fun Content(services: AppServices, nav: Nav, route: String?) {
        StubScreen(tabId, nav) // STUB: not built yet
    }
}
