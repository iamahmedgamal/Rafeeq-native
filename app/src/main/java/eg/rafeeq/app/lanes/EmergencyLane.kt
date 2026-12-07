package eg.rafeeq.app.lanes

import androidx.compose.runtime.Composable
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.family.rememberFamilyDialer
import eg.rafeeq.app.family.ui.FamilyScreen
import eg.rafeeq.app.family.ui.FamilyTab
import eg.rafeeq.app.nav.LaneEntry
import eg.rafeeq.app.nav.Nav

/**
 * Lane D emergency entry. It reuses the same device-local family record and emergency-card flow
 * as بيتك, opening directly on the emergency section. The whole lane remains absent from Play builds.
 */
object EmergencyLane : LaneEntry {
    override val tabId = "emergency"

    @Composable
    override fun Content(services: AppServices, nav: Nav, route: String?) {
        if (!services.flags.healthFeatures) return
        FamilyScreen(
            services = services,
            nav = nav,
            dialer = rememberFamilyDialer(),
            initialTab = FamilyTab.EMERGENCY.id
        )
    }

    override fun hidesAskFab(route: String?) = true
}
