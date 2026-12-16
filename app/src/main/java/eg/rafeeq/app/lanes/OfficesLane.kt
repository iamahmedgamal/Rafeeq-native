package eg.rafeeq.app.lanes

import androidx.compose.runtime.Composable
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.LaneEntry
import eg.rafeeq.app.nav.Nav
import androidx.compose.ui.platform.LocalContext
import eg.rafeeq.app.offices.BundledOfficesSource
import eg.rafeeq.app.offices.OfficeCats
import eg.rafeeq.app.offices.ui.OfficesScreen
import eg.rafeeq.app.offices.ui.ProviderOfficesLocation

/** Offices directory lane. Owned by that lane only. Mirrors SchoolsLane. */
object OfficesLane : LaneEntry {
    override val tabId = "offices"
    @Composable override fun Content(services: AppServices, nav: Nav, route: String?) {
        val ctx = LocalContext.current
        val source = androidx.compose.runtime.remember {
            BundledOfficesSource { runCatching { ctx.assets.open("data/offices.json").bufferedReader().use { it.readText() } }.getOrNull() }
        }
        val location = androidx.compose.runtime.remember { ProviderOfficesLocation(services.location) }
        OfficesScreen(services, nav, source = source, location = location, initialCat = OfficeCats.catFromRoute(route))
    }
}
