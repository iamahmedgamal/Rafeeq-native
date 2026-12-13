package eg.rafeeq.app.lanes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.LaneEntry
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.transit.FirestoreTransitCommunityRepository
import eg.rafeeq.app.transit.TransitCommunityRepository
import eg.rafeeq.app.transit.ui.TransitScreen

/** Lane C. Owned by that lane only. Replace the body of Content; keep the object name and tabId. */
object TransitLane : LaneEntry {
    override val tabId = "transit"
    @Composable override fun Content(services: AppServices, nav: Nav, route: String?) {
        // The real suggest-a-line backend (Firestore transitRoutes +
        // /api/transit) whenever the app has a Firebase config — the same
        // guard MainActivity uses for auth/entitlements. Without a config
        // there is no repository and the section shows its honest
        // unavailable state; NoBackend is never wired in production.
        val ctx = LocalContext.current
        val transitCommunity: TransitCommunityRepository? = remember(services, ctx) {
            try {
                // A capture build reads no production Firestore: see CAPTURE_NO_COMMUNITY in app/build.gradle.kts.
                if (!eg.rafeeq.app.BuildConfig.CAPTURE_NO_COMMUNITY &&
                    com.google.firebase.FirebaseApp.getApps(ctx).isNotEmpty()) {
                    FirestoreTransitCommunityRepository(
                        com.google.firebase.firestore.FirebaseFirestore.getInstance(),
                        services.auth,
                        services.http
                    )
                } else null
            } catch (e: Exception) {
                null
            }
        }
        TransitScreen(nav, services, route, transitCommunity)
    }
}
