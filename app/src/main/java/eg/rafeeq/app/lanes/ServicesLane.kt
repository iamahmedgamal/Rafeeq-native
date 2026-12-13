package eg.rafeeq.app.lanes

import androidx.compose.runtime.Composable
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.LaneEntry
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.services.ui.ServicesScreen

/** Lane G — government paperwork catalogue and service details. */
object ServicesLane : LaneEntry {
    override val tabId = "services"
    @Composable override fun Content(services: AppServices, nav: Nav, route: String?) {
        ServicesScreen(services = services, nav = nav, route = route)
    }
}
