package eg.rafeeq.app.nav

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.activity.compose.BackHandler
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.ui.home.RafeeqTabBar
import eg.rafeeq.app.ui.home.HomeScreen
import eg.rafeeq.app.ui.home.homeCards
import eg.rafeeq.app.ui.home.legacyTabs
import eg.rafeeq.app.ui.kit.StubScreen

/** One back stack of (tab, route). Opening a bottom-bar tab resets the stack to that tab. Home cards open lane entries by card id. */
class NavState : Nav {
    data class Dest(val tab: String, val route: String?)
    val stack = mutableStateListOf(Dest("home", null))
    val current get() = stack.last()
    override fun open(tab: String, route: String?) { if (tab in TABS) { stack.clear(); stack.add(Dest("home", null)); if (tab != "home") stack.add(Dest(tab, route)) } else stack.add(Dest(tab, route)) }
    override fun push(route: String) { stack.add(Dest(current.tab, route)) }
    override fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    override val canGoBack get() = stack.size > 1
    companion object { val TABS = setOf("home", "services", "transit", "worship", "family", "profile") }
}

@Composable
fun AppHost(services: AppServices, nav: NavState = remember { NavState() }) {
    val cur = nav.current
    BackHandler(enabled = nav.canGoBack) { nav.back() }
    // legacy mounts the offline banner in the shell, above every tab (App.jsx:1392), and it hides itself online
    Column(Modifier.fillMaxSize()) {
    eg.rafeeq.app.ui.kit.OfflineNoticeHost(services.connectivity, services.flags.healthFeatures)
    Box(Modifier.weight(1f)) {
    if (cur.tab == "home") {
        // A home target can carry a route: «expenses:add» means the expenses lane with the add route. Handing the whole
        // string to nav.open made it a tab id nobody routes, so the button landed on a stub screen instead.
        eg.rafeeq.app.ui.home.HomeRoute(services, onOpen = { target ->
            val cut = target.indexOf(':')
            if (cut > 0) nav.open(target.substring(0, cut), target.substring(cut + 1)) else nav.open(target)
        }, onTab = { nav.open(it) })
    } else {
        val entry = Routes.entries[cur.tab]
        Scaffold(containerColor = MaterialTheme.colorScheme.background, bottomBar = { RafeeqTabBar(legacyTabs(services.flags.healthFeatures), selected = if (cur.tab in NavState.TABS) cur.tab else nav.stack.firstOrNull { it.tab in NavState.TABS && it.tab != "home" }?.tab ?: "home", onSelect = { nav.open(it) }) }) { pad ->
            Box(Modifier.padding(pad).fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                if (cur.tab == "inbox") eg.rafeeq.app.inbox.InboxScreen(services, nav)
                else if (entry != null) entry.Content(services, nav, cur.route) else StubScreen(cur.tab, nav)
            }
            eg.rafeeq.app.tutorial.TutorialHost(cur.tab, services.store, healthFeatures = services.flags.healthFeatures)
        }
    }
    }
    }
}
