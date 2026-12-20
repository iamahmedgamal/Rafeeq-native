package eg.rafeeq.app.inbox

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import eg.rafeeq.app.community.CommunityDeepLink
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.i18n.HomeProfileChrome
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.ui.kit.ScreenScaffold
import androidx.compose.foundation.layout.height
import androidx.compose.ui.unit.dp

/**
 * The inbox portal (App.jsx 1524). The list is read from the local store under the legacy keys, so with nothing
 * stored the screen shows the legacy empty state. Opening it marks every entry seen, as the legacy tab does.
 */
@Composable
fun InboxScreen(services: AppServices, nav: Nav) {
    // The store can answer three things, and only one of them is «مفيش رسائل». A corrupt document used to be drawn
    // as an empty inbox, which told the person a fact about a list the app never managed to read.
    val state = remember { InboxStore.loadState(services.store) }
    val msgs = eg.rafeeq.app.storage.StoredRead.valueOrEmpty(state)
    val now = services.clock().epochSecond
    LaunchedEffect(msgs) { InboxStore.markSeen(services.store, msgs) }
    ScreenScaffold(HomeProfileChrome.tr("الإشعارات"), nav) {
        InboxBody(msgs, now, onOpenMsg = { m ->
            // Every actionable row lands on what it points at: a post row
            // carries its post (and comment) into the community lane as the
            // deep-link route, a tab row opens its tab.
            when (val dest = NotificationRouting.destination(m)) {
                is NotificationRouting.Destination.Post ->
                    nav.open(dest.tab, CommunityDeepLink.route(dest.postId, dest.commentId))
                is NotificationRouting.Destination.Tab -> nav.open(dest.tab)
                NotificationRouting.Destination.None -> Unit
            }
        }, broken = state is eg.rafeeq.app.storage.Stored.Broken)
        androidx.compose.foundation.layout.Spacer(androidx.compose.ui.Modifier.height(96.dp)) // clear of the floating R button
    }
}
