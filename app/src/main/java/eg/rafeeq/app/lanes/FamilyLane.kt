package eg.rafeeq.app.lanes

import androidx.compose.runtime.Composable
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.family.ui.FamilyScreen
import eg.rafeeq.app.nav.LaneEntry
import eg.rafeeq.app.nav.Nav

/**
 * Lane D. Offered in every build: the medical sections that the Play variant used to hide left the app on
 * 12 Dec 2026, so what is left of the tab (growth and parenting Q&A) is not something a store build hides.
 */
object FamilyLane : LaneEntry {
    override val tabId = "family"

    @Composable override fun Content(services: AppServices, nav: Nav, route: String?) {
        FamilyScreen(services, nav)
    }
}
