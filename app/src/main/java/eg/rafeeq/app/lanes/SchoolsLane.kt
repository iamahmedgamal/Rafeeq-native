package eg.rafeeq.app.lanes

import androidx.compose.runtime.Composable
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.LaneEntry
import eg.rafeeq.app.nav.Nav
import androidx.compose.ui.platform.LocalContext
import eg.rafeeq.app.schools.BundledSchoolsSource
import eg.rafeeq.app.schools.ui.ProviderSchoolsLocation
import eg.rafeeq.app.schools.ui.SchoolsScreen

/** Lane F. Owned by that lane only. */
object SchoolsLane : LaneEntry {
    override val tabId = "schools"
    @Composable override fun Content(services: AppServices, nav: Nav, route: String?) {
        // Wired for real: the bundled directory the app ships with, and the app's own location seam. Before this the
        // lane used the defaults, so a clean install landed on the offline state and could never reach the directory.
        val ctx = LocalContext.current
        val source = androidx.compose.runtime.remember {
            BundledSchoolsSource { runCatching { ctx.assets.open("data/schools.json").bufferedReader().use { it.readText() } }.getOrNull() }
        }
        val location = androidx.compose.runtime.remember { ProviderSchoolsLocation(services.location) }
        SchoolsScreen(services, nav, source = source, location = location)
    }
}
