package eg.rafeeq.app.lanes

import androidx.compose.runtime.Composable
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.LaneEntry
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.products.ui.ProductsScreen

/** Lane F: local product lookup and user-submitted suggestions. */
object ProductsLane : LaneEntry {
    override val tabId = "products"
    @Composable override fun Content(services: AppServices, nav: Nav, route: String?) {
        ProductsScreen(services, nav, startRoute = route)
    }
}
