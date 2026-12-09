package eg.rafeeq.app.nav

import androidx.compose.runtime.Composable
import eg.rafeeq.app.core.AppServices

/** Navigation handed to every lane. `push` opens a sub-screen of the current lane (route id is lane-defined), `back` pops. */
interface Nav { fun open(tab: String, route: String? = null); fun push(route: String); fun back(); val canGoBack: Boolean }

/** A lane exposes one entry. The registry below is the only shared file lanes plug into, and it is filled once by the foundation. */
interface LaneEntry {
    val tabId: String
    /** `route` is null for the lane root, otherwise a lane-defined sub-route. */
    @Composable fun Content(services: AppServices, nav: Nav, route: String?)
    /** Ask FAB hidden on these lane routes (worship, vault, emergency per legacy). */
    fun hidesAskFab(route: String?): Boolean = false
}

object Routes {
    /** tab id to entry. Lanes replace their stub by editing ONLY their own file under lanes/ (the entry class name stays). */
    val entries: Map<String, LaneEntry> by lazy {
        listOf<LaneEntry>(
            eg.rafeeq.app.lanes.ServicesLane, eg.rafeeq.app.lanes.TransitLane, eg.rafeeq.app.lanes.WorshipLane,
            eg.rafeeq.app.lanes.FamilyLane, eg.rafeeq.app.lanes.ProfileLane,
            eg.rafeeq.app.lanes.CommunityLane, eg.rafeeq.app.lanes.VaultLane, eg.rafeeq.app.lanes.ExpensesLane,
            eg.rafeeq.app.lanes.ProductsLane, eg.rafeeq.app.lanes.SchoolsLane, eg.rafeeq.app.lanes.OfficesLane, eg.rafeeq.app.lanes.BillsLane,
            eg.rafeeq.app.lanes.GoalsLane, eg.rafeeq.app.lanes.AbroadLane, eg.rafeeq.app.lanes.EmergencyLane,
            eg.rafeeq.app.lanes.CardsLane, eg.rafeeq.app.lanes.PermsLane,
        ).associateBy { it.tabId }
    }
}
