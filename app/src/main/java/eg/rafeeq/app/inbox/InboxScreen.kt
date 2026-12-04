package eg.rafeeq.app.inbox

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.nav.Nav
import eg.rafeeq.app.ui.kit.ScreenScaffold

/**
 * The inbox portal (App.jsx 1524). The list is read from the local store under the legacy keys, so with nothing
 * stored the screen shows the legacy empty state. Opening it marks every entry seen, as the legacy tab does.
 */
@Composable
fun InboxScreen(services: AppServices, nav: Nav) {
    val msgs = remember { InboxStore.load(services.store) }
    val now = services.clock().epochSecond
    LaunchedEffect(msgs) { InboxStore.markSeen(services.store, msgs) }
    ScreenScaffold("الإشعارات", nav) {
        InboxBody(msgs, now, onOpenMsg = { m -> if (m.targetTab.isNotEmpty()) nav.open(m.targetTab) })
    }
}
