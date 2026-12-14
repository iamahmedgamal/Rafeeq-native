package eg.rafeeq.app.lanes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import eg.rafeeq.app.community.CommunityDeepLink
import eg.rafeeq.app.community.FirestoreCommunityRepository
import eg.rafeeq.app.community.NoBackendCommunityRepository
import eg.rafeeq.app.community.ui.CommunityFeedScreen
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.LaneEntry
import eg.rafeeq.app.nav.Nav

/** Lane B. Owned by that lane only. Replace the body of Content; keep the object name and tabId. */
object CommunityLane : LaneEntry {
    override val tabId = "community"
    @Composable override fun Content(services: AppServices, nav: Nav, route: String?) {
        // Real Firestore backend when the app has a Firebase config (google-services.json is
        // gitignored and may be absent on a machine that is not building for Play); otherwise the
        // empty stub, same guard as ProfileLane's remoteTickets (ProfileLane.kt:129-141).
        val ctx = LocalContext.current
        val repo = remember {
            try {
                if (com.google.firebase.FirebaseApp.getApps(ctx).isNotEmpty()) {
                    FirestoreCommunityRepository(
                        com.google.firebase.firestore.FirebaseFirestore.getInstance(),
                        com.google.firebase.auth.FirebaseAuth.getInstance()
                    )
                } else NoBackendCommunityRepository
            } catch (e: Exception) { NoBackendCommunityRepository }
        }
        // A notification tap arrives as the lane route (post:<id>[:comment:<id>],
        // see CommunityDeepLink): open that post's thread, scroll to it and
        // highlight the named comment instead of landing on the plain feed.
        val target = CommunityDeepLink.parse(route)
        CommunityFeedScreen(
            nav, services, repo,
            initialOpenPostId = target?.postId,
            initialHighlightCommentId = target?.commentId
        )
    }
}
