package eg.rafeeq.app.lanes

import androidx.compose.runtime.Composable
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.LaneEntry
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.community.NoBackendCommunityRepository
import eg.rafeeq.app.community.ui.CommunityFeedScreen

/** Lane B. Owned by that lane only. Replace the body of Content; keep the object name and tabId. */
object CommunityLane : LaneEntry {
    override val tabId = "community"
    @Composable override fun Content(services: AppServices, nav: Nav, route: String?) {
        CommunityFeedScreen(nav, services, NoBackendCommunityRepository)
    }
}
