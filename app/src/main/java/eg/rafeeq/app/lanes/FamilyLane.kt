package eg.rafeeq.app.lanes

import androidx.compose.runtime.Composable
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.family.ui.FamilyScreen
import eg.rafeeq.app.nav.LaneEntry
import eg.rafeeq.app.nav.Nav

/**
 * Lane D. Hidden in the Play build exactly as legacy hides it (healthFeatures is !playBuild), and the
 * lane body is kept in the tree rather than deleted. Every entry point inside it stays guarded the same way.
 */
object FamilyLane : LaneEntry {
    override val tabId = "family"

    @Composable override fun Content(services: AppServices, nav: Nav, route: String?) {
        if (!services.flags.healthFeatures) return
        FamilyScreen(services, nav, dialer = eg.rafeeq.app.family.rememberFamilyDialer())
    }
}
