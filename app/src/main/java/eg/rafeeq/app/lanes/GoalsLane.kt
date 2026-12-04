package eg.rafeeq.app.lanes

import androidx.compose.runtime.Composable
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.goals.ui.GoalsScreen
import eg.rafeeq.app.nav.LaneEntry
import eg.rafeeq.app.nav.Nav

/** Lane E. Owned by that lane only. Replace the body of Content; keep the object name and tabId. */
object GoalsLane : LaneEntry {
    override val tabId = "goals"
    @Composable override fun Content(services: AppServices, nav: Nav, route: String?) {
        GoalsScreen(services, nav)
    }
}
