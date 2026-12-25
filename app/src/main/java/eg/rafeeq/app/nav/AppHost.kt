@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package eg.rafeeq.app.nav

import eg.rafeeq.app.ui.kit.RfButton
import eg.rafeeq.app.i18n.HomeProfileChrome
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.unit.dp
import androidx.activity.compose.BackHandler
import eg.rafeeq.app.core.AppServices
import eg.rafeeq.app.ui.home.RafeeqTabBar
import eg.rafeeq.app.ui.home.HomeScreen
import eg.rafeeq.app.ui.home.homeCards
import eg.rafeeq.app.ui.home.legacyTabs
import eg.rafeeq.app.ui.home.AskFabHost
import eg.rafeeq.app.ui.kit.StubScreen
import eg.rafeeq.app.config.RemoteConfig
import eg.rafeeq.app.config.RemoteConfigStore

/** One back stack of (tab, route). Opening a bottom-bar tab resets the stack to that tab. Home cards open lane entries by card id. */
class NavState : Nav {
    data class Dest(val tab: String, val route: String?)
    val stack = mutableStateListOf(Dest("home", null))
    val current get() = stack.last()
    override fun open(tab: String, route: String?) {
        // Whitelist first: a target that arrives as data (banner, inbox row,
        // widget, search) and is not a real destination is ignored, staying
        // where the user is instead of landing on a stub screen.
        if (!NavTargets.isAllowed(tab)) return
        if (tab in TABS) { stack.clear(); stack.add(Dest("home", null)); if (tab != "home") stack.add(Dest(tab, route)) } else stack.add(Dest(tab, route))
    }
    override fun push(route: String) { stack.add(Dest(current.tab, route)) }
    override fun back() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    override val canGoBack get() = stack.size > 1
    // A tab root sits on [home, tab] with no route: open() resets the stack that way, and a
    // pushed sub-screen adds a route, so depth alone cannot tell root from pushed — the tab
    // and the empty route together can. Home itself (size 1) is a root too.
    override val atTabRoot get() = current.route == null && (stack.size == 1 || (stack.size == 2 && current.tab in TABS))
    // «بيتك» is removed from both builds (Ahmed, 13 Dec 2026); a stale family target is not whitelisted and open() ignores it.
    companion object {
        val TABS = setOf("home", "services", "transit", "worship", "profile")

        /**
         * The stack survives rotation and process death (21 Dec, Muse): AppHost held it in a plain `remember`,
         * so a rotation dropped the person back on home. Each entry saves as "tab|route" — a String list needs
         * no Parcelable — and a stack that restores empty falls back to home rather than crashing on last().
         */
        val Saver: androidx.compose.runtime.saveable.Saver<NavState, List<String>> =
            androidx.compose.runtime.saveable.Saver(
                save = { n -> n.stack.map { d -> d.tab + "|" + (d.route ?: "") } },
                restore = { saved ->
                    NavState().also { n ->
                        n.stack.clear()
                        saved.forEach { item ->
                            val tab = item.substringBefore('|')
                            val route = item.substringAfter('|', "").takeIf { it.isNotEmpty() }
                            if (tab.isNotEmpty()) n.stack.add(Dest(tab, route))
                        }
                        if (n.stack.isEmpty()) n.stack.add(Dest("home", null))
                    }
                },
            )
    }
}

@Composable
fun AppHost(
    services: AppServices,
    nav: NavState = androidx.compose.runtime.saveable.rememberSaveable(saver = NavState.Saver) { NavState() },
    initialRoute: String? = null, routeRequest: String? = null,
    /** Bumped by the caller on every delivered route, so the same destination twice still navigates (21 Dec, Muse). */
    routeNonce: Long = 0L,
) {
    // Widget deep links land on their own screen, not home. Only known
    // section ids are honoured; anything else stays on home.
    val knownRoutes = setOf("worship", "expenses", "community", "inbox", "services", "transit", "profile")
    fun openDeepRoute(raw: String?) {
        if (raw.isNullOrBlank()) return
        when {
            raw.startsWith("post:") -> nav.open("community", raw)
            raw in knownRoutes -> nav.open(raw)
        }
    }
    LaunchedEffect(initialRoute) { openDeepRoute(initialRoute) }
    LaunchedEffect(routeRequest, routeNonce) { openDeepRoute(routeRequest) }
    val cur = nav.current
    // Remote control: dashboard section toggles arrive as a data pack (local
    // read only). A disabled section is unreachable — tile/tab hidden by the
    // home and tab bar, and any deep link or restored stack landing on it
    // gets the honest disabled screen below instead of the lane.
    val remote by RemoteConfigStore.state.collectAsState()
    val health = services.flags.healthFeatures
    val disabledIds = remember(remote, health) { remote.disabledIds(health) }
    // While the first-visit guide is open the Ask pill hides: it floats over the
    // Scaffold content, and the guide's «فهمت» row is exactly where it sits.
    var tutorialOpen by remember { mutableStateOf(false) }
    // The button is ALWAYS visible (Muse, 20 Dec, overriding the earlier
    // scroll rule): AskFabRule.onScroll/onDelta both set visible = true, and
    // the bottom clearance is what keeps the last row clear of it. This
    // comment used to describe a hide-on-scroll rule the code no longer had.
    // The shell still observes nested-scroll deltas without consuming any,
    // so a screen's own scroller drives the same single button. There is NO timed
    // auto-return: the old 600ms return re-covered the exact text the
    // user had stopped to read (4bba0ded review: subscription upload
    // paragraph, LRT fare, account permissions card, products card).
    var askScrollVisible by remember { mutableStateOf(true) }
    val askFabRule = remember { eg.rafeeq.app.ui.home.AskFabRule.State() }
    val fabDensity = androidx.compose.ui.platform.LocalDensity.current.density
    val askScrollConnection = remember(fabDensity) {
        object : NestedScrollConnection {
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                // consumed.y < 0 is scrolling down through the content;
                // the rule's delta is positive in that direction.
                val atTop = eg.rafeeq.app.ui.home.FabScroll.known.value &&
                    eg.rafeeq.app.ui.home.FabScroll.px.value <= eg.rafeeq.app.ui.home.AskFabRule.NEAR_TOP_DP * fabDensity
                askScrollVisible = askFabRule.onDelta(-consumed.y / fabDensity, atTop = atTop)
                return Offset.Zero
            }
        }
    }
    // Every arrival starts visible, tab or pushed route alike: the rule is a
    // scroll rule, not an arrival rule, and there is no timed auto-return.
    LaunchedEffect(cur.tab, cur.route) { askFabRule.reset(); askScrollVisible = true }
    BackHandler(enabled = nav.canGoBack) { nav.back() }
    // legacy mounts the offline banner in the shell, above every tab (App.jsx:1392), and it hides itself online
    // The crash report needs to know where the person was; the shell is the one place that always knows.
    eg.rafeeq.app.core.ScreenTrace.route = if (cur.route.isNullOrEmpty()) cur.tab else cur.tab + "/" + cur.route
    // One insets owner for the top: the shell pads for the status bar once
    // and consumes it, so the banners above the screen and the screen's own
    // header below never stack two status insets (the header's own
    // statusBarsPadding is then a no-op in the app, and still correct when a
    // screen is hosted standalone). The bottom is owned the same way: the
    // tab bar pads for the navigation bar, Scaffold hands that height to the
    // content as its bottom padding, and the Ask FAB — an overlay sibling,
    // not content — offsets itself from the same bar. Nobody counts a bar
    // twice.
    // The reader host owns the flag; the shell reads it once, here, for both the top inset and the tab bar.
    val mushafReaderOpen = eg.rafeeq.app.mushaf.MushafReaderVisibility.open
    // The Mushaf reader is the one screen that owns the whole window: it hides the system bars and pads itself for
    // the display cutout. With the shell's status-bar padding still applied, the reader started below a 50dp strip
    // that nothing painted — pure black over a #091D20 page (measured on the emulator, 22 Dec: rows 0-150 of
    // 61-mushaf were (0,0,0) while the page was (9,29,32)). The padding is dropped only while the reader is open;
    // every other screen keeps the single top insets owner it has always had.
    // While the reader is open the shell paints the reader's own ground, so no strip of the shell's background can
    // show above or below the page. Every other screen keeps the shell's background.
    val shellGround = eg.rafeeq.app.mushaf.MushafReaderVisibility.ground ?: MaterialTheme.colorScheme.background
    Column(
        Modifier.fillMaxSize()
            // The navigation-bar inset belongs to the shell's root, not to the tab bar (main, 22 Dec). Inside the
            // Scaffold it was already consumed, so `windowInsetsPadding(navigationBars)` on the bar resolved to
            // zero and the bar drew underneath the system buttons: at 1.3x the labels were shaved exactly where
            // the system bar starts, and a taller canvas changed nothing because the clip was never about height.
            // Taken here - outside the Scaffold, from a source nothing has consumed - the whole shell sits above
            // the system bar, and the reader keeps the full screen it needs.
            .then(
                if (mushafReaderOpen) Modifier
                else Modifier.statusBarsPadding().navigationBarsPadding()
            )
            .background(shellGround)
    ) {
    eg.rafeeq.app.core.CrashBanner()
    eg.rafeeq.app.ui.kit.OfflineNoticeHost(services.connectivity, services.flags.healthFeatures)
    // The dashboard can mark a build as no longer supported; that wall sits above every tab, in the shell, so no
    // route can be reached around it. Optional updates stay a banner on the home screen.
    eg.rafeeq.app.profile.MandatoryUpdateGate(services)
    Box(Modifier.weight(1f)) {
    // One Crossfade for every tab, home included (21 Dec, Ahmed's video): home used to sit outside the
    // Scaffold + Crossfade, so switching to or from it happened in a single frame and the outgoing screen
    // could still be drawn for a moment — the clipped header button. Both branches now live inside the same
    // fade, and the tab bar is drawn by the same Scaffold for every tab.
        // The Mushaf reader is a full-screen overlay inside the worship tab:
        // while it is open the bottom tab bar and the Ask-Rafeeq pill hide
        // (both covered the page and its slider in Ahmed's video). The
        // reader host owns the flag; every other screen is untouched.
        Scaffold(containerColor = MaterialTheme.colorScheme.background, bottomBar = {
            if (!mushafReaderOpen && !eg.rafeeq.app.pro.ui.ProCheckoutVisibility.open) RafeeqTabBar(legacyTabs(disabledIds), selected = if (cur.tab in NavState.TABS) cur.tab else nav.stack.firstOrNull { it.tab in NavState.TABS && it.tab != "home" }?.tab ?: "home", onSelect = { nav.open(it) })
        }) { pad ->
            // The floating «اسأل رفيق» button reserves its band once, here, and only where it is composed
            // (Ahmed, 22 Dec: «الحجز يبقى على مستوى الـAppHost مش على كل شاشة لوحدها»). Its top edge sits
            // FAB_BOTTOM_OFFSET + FAB_TOUCH - TAB_BAR above the tab bar, so the content viewport ends there and
            // no scroller can carry a row under the button. Per-screen reserves stay as they are; this is the
            // guarantee that holds even on a screen nobody remembered to pad — and it is a guarantee about the
            // pill, so a screen without the pill does not pay for it.
            // The shell reserves no band at all now (main, 23 Dec): the strip under the content was one of the six
            // things Ahmed filmed, and his own rule is that the floating pill sits over the content rather than
            // pushing it up. The clearance is each scroller's own bottom padding (ScreenScaffold and HomeScreen).
            // `askPillHere` still decides where the pill is drawn: home draws its own, the permissions intro has
            // none, the Mushaf reader is a full-screen page the pill must not shrink, a dashboard-disabled «ask»
            // section has nothing to float, and the first-visit guide covers it.
            val askPillHere = eg.rafeeq.app.ui.EdgeClearance.fabBandReserved(
                tab = cur.tab,
                mushafReaderOpen = mushafReaderOpen,
                askEnabled = remote.isEnabled("ask", health),
                tutorialOpen = tutorialOpen,
            ) && WindowInsets.ime.getBottom(androidx.compose.ui.platform.LocalDensity.current) == 0
            // The pill is drawn here, in the shell, and not inside home's content (22 Dec). Home composed it and
            // pushed it into the band with `offset(y = FAB_BAND_DP)`; the band below is drawn AFTER the content, so
            // the pill was painted over by it — the tree had it at [978,2016][1122,2160] and the frame showed the
            // band's colour. Nothing inside the content can be drawn above a sibling of the content, so the pill is
            // a sibling: same numbers, same bounds, one place that draws it and nothing drawing over it.
            // testTagsAsResourceId exposes Modifier.testTag as a resource-id in the accessibility tree, so the
            // harness can find a named element (the version line first). It adds nothing for a person using the
            // screen - TalkBack reads the text, not the tag.
            Box(Modifier.padding(pad).fillMaxSize().semantics { testTagsAsResourceId = true }) {
            androidx.compose.runtime.CompositionLocalProvider(
                eg.rafeeq.app.ui.LocalFabContentClearance provides
                    (askPillHere && askScrollVisible && !eg.rafeeq.app.pro.ui.ProCheckoutVisibility.open)
            ) {
            Column(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxWidth().nestedScroll(askScrollConnection).background(MaterialTheme.colorScheme.background)) {
                    // Calm tab transition: a short fade, no slide, no bounce.
                    // Keyed by tab only, so moving inside a section (routes,
                    // sheets, the Mushaf reader) never re-animates or resets.
                    // Scroll and field state survive a tab switch (main, 22 Dec): without a holder the content is
                    // disposed on every switch, so coming back to a tab landed at the top of a list the person had
                    // already scrolled. Keyed by tab, so each tab keeps its own.
                    val tabStates = androidx.compose.runtime.saveable.rememberSaveableStateHolder()
                    androidx.compose.animation.Crossfade(targetState = cur.tab, animationSpec = eg.rafeeq.app.ui.kit.RafeeqMotion.spec(eg.rafeeq.app.ui.kit.RafeeqMotion.BASE), label = "tab-fade") { tab ->
                        tabStates.SaveableStateProvider(tab) {
                        if (tab == "home") {
                            // A home target can carry a route: «expenses:add» means the expenses lane with the
                            // add route. Handing the whole string to nav.open made it a tab id nobody routes,
                            // so the button landed on a stub screen instead.
                            eg.rafeeq.app.ui.home.HomeRoute(services, onOpen = { target ->
                                // A service detail target is «service:<id>» (search, aliases); the lane is
                                // «services» and ServicesScreen reads the whole route. Splitting it like
                                // «expenses:add» would open a «service» tab that does not exist.
                                if (target.startsWith("service:")) nav.open("services", target)
                                else {
                                    val cut = target.indexOf(':')
                                    if (cut > 0) nav.open(target.substring(0, cut), target.substring(cut + 1)) else nav.open(target)
                                }
                            }, onTab = { nav.open(it) })
                        }
                        else if (!remote.isEnabled(tab, health)) DisabledSectionScreen(remote, tab) { nav.open("home") }
                        else if (tab == "inbox") eg.rafeeq.app.inbox.InboxScreen(services, nav)
                        else {
                            // Motion 1 and 2 (22 Dec paper): a page entering inside a section slides 12dp from the
                            // side it comes from and fades in over 200ms; going back is the exact reverse. The
                            // direction comes from the stack's depth, so a push and a pop never look the same. Both
                            // pass through RafeeqMotion.spec, so reduce motion turns them into a snap - and a snap
                            // is still a complete screen, never a missing one.
                            val routeKey = if (tab == cur.tab) cur.route else null
                            var lastDepth by remember { androidx.compose.runtime.mutableIntStateOf(nav.stack.size) }
                            val depth = nav.stack.size
                            androidx.compose.runtime.SideEffect { lastDepth = depth }
                            val forward = depth >= lastDepth
                            val routeOffsetPx = with(androidx.compose.ui.platform.LocalDensity.current) { 12.dp.roundToPx() }
                            val routeDirection = if (androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl) -1 else 1
                            // spec() is @Composable, so it is called here and the lambdas below only read the result.
                            val fadeSpec = eg.rafeeq.app.ui.kit.RafeeqMotion.spec<Float>(eg.rafeeq.app.ui.kit.RafeeqMotion.BASE)
                            val offsetSpec = eg.rafeeq.app.ui.kit.RafeeqMotion.spec<androidx.compose.ui.unit.IntOffset>(eg.rafeeq.app.ui.kit.RafeeqMotion.BASE)
                            androidx.compose.animation.AnimatedContent(
                                targetState = routeKey,
                                transitionSpec = {
                                    val enterOffset = (if (forward) routeOffsetPx else -routeOffsetPx) * routeDirection
                                    val exitOffset = -enterOffset
                                    (androidx.compose.animation.fadeIn(animationSpec = fadeSpec) +
                                        androidx.compose.animation.slideInHorizontally(
                                            animationSpec = offsetSpec,
                                            initialOffsetX = { enterOffset },
                                        )).togetherWith(
                                        androidx.compose.animation.fadeOut(animationSpec = fadeSpec) +
                                            androidx.compose.animation.slideOutHorizontally(
                                                animationSpec = offsetSpec,
                                                targetOffsetX = { exitOffset },
                                            ),
                                    )
                                },
                                label = "route-enter",
                            ) { r ->
                                Routes.entries[tab]?.Content(services, nav, r) ?: StubScreen(tab, nav)
                            }
                        }
                        }
                    }
                }
                // No reserved band under the content (main, 23 Dec, from Ahmed's video 00:04-00:14: «شريط فاضي
                // ضخم بيقص المحتوى»). The strip existed to keep the floating pill off the content, and Ahmed's own
                // rule is that the pill floats over it: «الـR العائم ده عادي وثابت». The clearance moved into each
                // scroller's own bottom padding instead, so the last row can still reach the top of the bar.
            }
            // Home publishes whether the pill belongs on screen and where its content has scrolled to; the shell
            // only draws it. The pill keeps FAB_GAP_DP above the tab bar here exactly as it does on every other
            // screen (muse, 23 Dec: no special case for home), and the band above is FAB_TOUCH_DP + FAB_GAP_DP.
            if (askPillHere && cur.tab == "home" && eg.rafeeq.app.ui.home.AskPill.shown) {
                eg.rafeeq.app.ui.home.AskFab(
                    scrollPx = eg.rafeeq.app.ui.home.AskPill.scrollPx.toInt(),
                    onClick = { eg.rafeeq.app.ui.home.AskPill.request() },
                    forceVisible = eg.rafeeq.app.ui.home.AskPill.forceVisible,
                    scrollable = eg.rafeeq.app.ui.home.AskPill.scrollable,
                    modifier = Modifier.padding(end = 16.dp, bottom = eg.rafeeq.app.ui.EdgeClearance.FAB_GAP_DP.dp),
                )
            }
            }
            }
            // Bounded to the Scaffold content padding: the guide overlay stops
            // above the tab bar, so the tabs stay visible and tappable while it
            // is open (a Dialog used to cover them and eat the tap).
            eg.rafeeq.app.tutorial.TutorialHost(
                cur.tab, services.store, healthFeatures = services.flags.healthFeatures,
                modifier = Modifier.padding(pad),
                onOpenChange = { tutorialOpen = it },
            )
        }
        // Ask Rafeeq pill on every non-home screen; home keeps its own
        // scroll-aware pill, so the host pill must stay hidden there or
        // two pills stack in the same corner and the host's always-visible
        // one defeats home's hide-on-scroll. Not composed at all on the
        // permissions intro or while the Mushaf reader is open (video2 —
        // it covered the page and its slider); hidden while the
        // first-visit guide is open (report39 — it floats over the
        // guide's «فهمت» row); the host itself hides it while the
        // assistant sheet or keyboard is open. Worship and emergency keep
        // the pill, matching web. A dashboard-disabled «ask» section hides
        // its entry too, the same rule the web shell applies; the toggle
        // must not leave a working assistant behind.
        // The assistant button goes with the tab bar (Gemini review, 24 Dec): the Pro checkout already drops the
        // bar, and a floating button over a payment screen is one more way out of a flow that is meant to be one
        // straight line.
        if (cur.tab != "perms" && !mushafReaderOpen && !eg.rafeeq.app.pro.ui.ProCheckoutVisibility.open) AskFabHost(
            services,
            hidden = tutorialOpen || !remote.isEnabled("ask", health) || cur.tab == "home",
            scrollVisible = askScrollVisible,
        )
    }
    }
}

/** Honest state for a dashboard-disabled section: named, explained, one way back. Never a crash, never a dead lane. */
@Composable
private fun DisabledSectionScreen(remote: RemoteConfig, tab: String, onHome: () -> Unit) {
    val section = remote.section(tab)
    val english = eg.rafeeq.app.i18n.Strings.lang == "en"
    Column(
        Modifier.fillMaxSize().padding(androidx.compose.foundation.layout.PaddingValues(24.dp)),
        verticalArrangement = Arrangement.Center,
    ) {
        androidx.compose.material3.Text(
            (if (english) section.titleEn else section.title).ifBlank { HomeProfileChrome.tr("القسم ده متاحش دلوقتي") },
            style = MaterialTheme.typography.titleLarge,
        )
        androidx.compose.foundation.layout.Spacer(Modifier.height(8.dp))
        androidx.compose.material3.Text(
            (if (english) section.maintenanceEn else section.maintenance).ifBlank { HomeProfileChrome.tr("القسم ده متوقف مؤقتاً من الإدارة، وباقي التطبيق شغال عادي.") },
            style = MaterialTheme.typography.bodyMedium,
        )
        androidx.compose.foundation.layout.Spacer(Modifier.height(16.dp))
        RfButton(HomeProfileChrome.tr("ارجع للرئيسية"), onHome)
    }
}
