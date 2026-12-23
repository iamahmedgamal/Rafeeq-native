package eg.rafeeq.app.lanes

import androidx.compose.runtime.Composable
import androidx.compose.ui.platform.LocalContext
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.LaneEntry
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.services.PaperGuide
import eg.rafeeq.app.services.ServiceCatalog
import eg.rafeeq.app.services.ui.PaperGuideScreen
import eg.rafeeq.app.services.ui.ServicesScreen

/** Lane G — government paperwork catalogue and service details. */
object ServicesLane : LaneEntry {
    override val tabId = "services"

    /**
     * The lane renders two screens, not one (main, 23 Dec).
     *
     * The papers checklist has pushed `PaperGuide.route(...)` since 19 Dec, and nothing ever answered that route:
     * `PaperGuideScreen` existed but had no caller, so tapping a paper navigated to a route with no screen and the
     * paper opened on nothing - exactly the defect Ahmed reported on «بطاقة لأول مرة أقل من 15 سنة». The route is
     * parsed here and the paper page is drawn for it; every other route stays the catalogue screen.
     */
    @Composable override fun Content(services: AppServices, nav: Nav, route: String?) {
        val paper = PaperGuide.parseRoute(route)
        if (paper != null) {
            val context = LocalContext.current
            val catalog = ServiceCatalog.load(context)
            val service = catalog.firstOrNull { it.id == paper.first }
            if (service != null) {
                PaperGuideScreen(service = service, caseId = paper.second, index = paper.third, catalog = catalog, nav = nav)
                return
            }
            // A route to a service that is no longer in the catalogue: say it rather than draw an empty page.
            ServicesScreen(services = services, nav = nav, route = null)
            return
        }
        ServicesScreen(services = services, nav = nav, route = route)
    }
}
