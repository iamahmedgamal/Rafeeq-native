package eg.rafeeq.app.lanes

import androidx.compose.runtime.Composable
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.LaneEntry
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.schools.ui.SchoolsScreen

/** Lane F. Owned by that lane only. */
object SchoolsLane : LaneEntry {
    override val tabId = "schools"
    @Composable override fun Content(services: AppServices, nav: Nav, route: String?) {
        SchoolsScreen(services, nav)
    }
}
