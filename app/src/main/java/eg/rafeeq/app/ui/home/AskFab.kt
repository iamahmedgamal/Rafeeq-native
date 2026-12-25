package eg.rafeeq.app.ui.home

import androidx.compose.ui.platform.LocalContext

import eg.rafeeq.app.i18n.HomeProfileChrome

import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq

/**
 * Ahmed's FAB rule: 44dp, physical right, low; hide on scroll DOWN, show on
 * scroll UP, and show again on RETURNING to the top. It does NOT show merely
 * for arriving at the top: on first display it sat over unread text on home
 * (the reorder hint), subscription, transit, account and products
 * (4bba0ded screenshot review), and no side lane may be carved for it
 * (Ahmed, 2026-12-18: full width, bottom clearance only). So a screen starts
 * with the button hidden; the first scroll up — or coming back to the top
 * after having scrolled — brings it in. A screen whose content fits without
 * scrolling shows it at once: the 96dp bottom clearance then guarantees it
 * floats in the void under the last row, over nothing.
 *
 * Deltas ACCUMULATE toward the threshold. The old per-event rule compared
 * each event's delta alone, so a slow scroll (many small events) never
 * crossed it and the button never hid; the shell additionally auto-returned
 * it 600ms after any stop, re-covering the text the user had stopped to
 * read. Both are gone: no timed return, ever.
 * Pure state machine below so the rule is unit-tested, not eyeballed.
 */
object AskFabRule {
    const val NEAR_TOP_DP = 24f
    const val DELTA_DP = 24f

    class State {
        var visible: Boolean = true
            private set
        private var accumulatedDp = 0f
        private var hasScrolled = false

        /**
         * Visible on arrival and on short screens (bottom clearance keeps the
         * last row above it); a scroll DOWN past the threshold hides it and a
         * scroll UP — or returning near the top — brings it back. That is the
         * locked rule (Ahmed's 464 video: it sat over «الرئيسية» and over the
         * text being read); the always-visible stub that replaced it made
         * every comment about hiding a lie.
         */
        fun reset() {
            visible = true
            accumulatedDp = 0f
            hasScrolled = false
        }

        /**
         * One scroll observation. [deltaDp] is positive when the offset grew
         * (scrolling down through the content), negative scrolling back up.
         * [scrollable] false means the content fits the viewport: there is nothing to travel, so the button
         * that exists to travel it stays away (main, 20 Dec — it used to appear on exactly those screens and
         * sit over the last card for no reason).
         */
        fun onScroll(scrollDp: Float, deltaDp: Float, scrollable: Boolean = true): Boolean {
            if (!scrollable) { visible = true; accumulatedDp = 0f; return visible }
            if (scrollDp > NEAR_TOP_DP) hasScrolled = true
            if (scrollDp <= NEAR_TOP_DP && hasScrolled) {
                visible = true; accumulatedDp = 0f; return visible
            }
            return accumulate(deltaDp)
        }

        /** Deltas accumulate toward [DELTA_DP] in one direction; reversing resets the run. */
        private fun accumulate(deltaDp: Float): Boolean {
            if (deltaDp == 0f) return visible
            accumulatedDp = if ((accumulatedDp > 0f) == (deltaDp > 0f)) accumulatedDp + deltaDp else deltaDp
            if (accumulatedDp >= DELTA_DP) { visible = false; accumulatedDp = 0f }
            else if (accumulatedDp <= -DELTA_DP) { visible = true; accumulatedDp = 0f }
            return visible
        }

        /**
         * Delta-only observation for the shell, which sees nested-scroll
         * deltas from screens that own a LazyColumn and publish no offset.
         * [atTop] is only trusted when the screen publishes its offset
         * (FabScroll.known); otherwise scrolling up past the accumulated
         * threshold is what brings the button back, before the top.
         */
        fun onDelta(deltaDp: Float, atTop: Boolean = false): Boolean {
            if (deltaDp > 0f) hasScrolled = true
            if (atTop && hasScrolled) { visible = true; accumulatedDp = 0f; return visible }
            return accumulate(deltaDp)
        }
    }
}

/**
 * Ahmed's recorded decision (7 Dec, confirmed 13 Dec): a circular R-logo
 * button — 44dp visual circle centred in a 48dp touch target, nile,
 * physical right 12dp even in RTL, low. No text pill. Accessible name
 * «اسأل رفيق». Bottom clearance reserves offset+48+gap = 164.
 */
@Composable
fun AskFab(
    scrollPx: Int,
    onClick: () -> Unit = {},
    forceVisible: Boolean? = null,
    scrollable: Boolean = true,
    /** Where the caller puts it. The shell places it in the band; nothing inside moves it there any more. */
    modifier: Modifier = Modifier,
) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val density = LocalDensity.current
    // Hidden on arrival (see AskFabRule): the first viewport is read
    // uncovered; scroll up or a return to the top brings the button in.
    // The breath, exactly as the motion spec (main, 22 Dec) sets it: three cycles then rest - an endless loop
    // read as a notification, not as a living button, and invalidated the layer every frame on every screen.
    // Range 1.04, 1800ms a direction, EaseInOutSine (0.37, 0, 0.63, 1): the curve is what makes it breathe
    // instead of stopping at both ends. Reduced motion is zero movement.
    val reduceMotion = eg.rafeeq.app.ui.kit.RafeeqMotion.reduced()
    val context = LocalContext.current
    val quietAttention = reduceMotion ||
        (context.getSystemService(android.content.Context.ACCESSIBILITY_SERVICE) as? android.view.accessibility.AccessibilityManager)?.isTouchExplorationEnabled == true ||
        (context.getSystemService(android.content.Context.POWER_SERVICE) as? android.os.PowerManager)?.isPowerSaveMode == true
    var busy by remember { mutableStateOf(false) }
    var scrollBusy by remember { mutableStateOf(false) }
    var scrollTick by remember { mutableStateOf(0) }
    val halo = remember { androidx.compose.animation.core.Animatable(0f) }
    var attentionPlayed by remember { mutableStateOf(false) }
    val press = remember { androidx.compose.animation.core.Animatable(1f) }
    val breathEase = androidx.compose.animation.core.CubicBezierEasing(0.37f, 0f, 0.63f, 1f)
    val pressEase = androidx.compose.animation.core.CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val rule = remember { AskFabRule.State() }
    // Visible on arrival; the shell's scroll rule hides it going down and
    // brings it back going up (AskFabRule), and the bottom clearance keeps
    // short content above it instead of under it.
    var visible by remember { mutableStateOf(true) }
    var lastScrollPx by remember { mutableStateOf(scrollPx) }
    LaunchedEffect(scrollPx, scrollable) {
        val deltaDp = (scrollPx - lastScrollPx) / density.density
        visible = rule.onScroll(scrollPx / density.density, deltaDp, scrollable)
        lastScrollPx = scrollPx
        // A scroll stops the breath on the spot; it returns only after 12s without one (motion spec, rule 2).
        if (deltaDp != 0f) { scrollBusy = true; scrollTick++ }
        // No timed auto-return: it re-covered text/buttons in the 73651db3 sweep.
    }
    val shown = forceVisible ?: visible
    // Attention is a short halo, not an endlessly breathing icon. It never moves the hit box.
    // Play once on a genuine visible entry, stop immediately during interaction or motion suppression.
    LaunchedEffect(shown) { if (!shown) attentionPlayed = false }
    val breathing = shown && !quietAttention && !busy && !scrollBusy
    LaunchedEffect(breathing) {
        if (!breathing) { halo.snapTo(0f); return@LaunchedEffect }
        if (attentionPlayed) return@LaunchedEffect
        kotlinx.coroutines.delay(1_200)
        attentionPlayed = true
        repeat(2) {
            halo.animateTo(0.82f, tween(550, easing = breathEase))
            halo.animateTo(0f, tween(750, easing = breathEase))
        }
    }
    LaunchedEffect(scrollTick) {
        if (scrollTick > 0) { kotlinx.coroutines.delay(12_000); scrollBusy = false }
    }
    // Press and release: 100ms down to 0.94, 160ms back, on the same curve the spec names.
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    LaunchedEffect(pressed, reduceMotion) {
        if (reduceMotion) { press.snapTo(1f); return@LaunchedEffect }
        press.animateTo(if (pressed) 0.94f else 1f, tween(if (pressed) 100 else 160, easing = pressEase))
    }
    LaunchedEffect(pressed) { busy = pressed }
    val t by animateFloatAsState(if (shown) 0f else 1f, eg.rafeeq.app.ui.kit.RafeeqMotion.spec<Float>(eg.rafeeq.app.ui.kit.RafeeqMotion.BASE), label = "askfab")
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        // No inset padding of its own (22 Dec): the host measures the bar INCLUDING its navigation-bar padding and
        // passes that as bottom padding, so counting the inset here as well pushed the pill a whole inset too high on
        // Android 15+, where edge-to-edge is enforced. Home's pill lives inside the Scaffold content and needs none.
        // Where the pill sits is the caller's business now (22 Dec). It used to be moved into the band from
        // inside home's content with `offset(y = FAB_BAND_DP)` — and the shell paints that band after the content,
        // so the pill was drawn underneath it: the tree had it at [978,2016][1122,2160] and the frame showed the
        // band's colour (473). The shell hands in the padding instead, and nothing here can push it under a surface
        // drawn later. The nav inset is still counted once, by the tab bar.
        Box(
            Modifier.fillMaxSize().then(modifier),
            contentAlignment = Alignment.BottomEnd,
        ) {
            // 48dp touch target; the 44dp visual circle is centred in it.
            Box(
                // Hidden where it stands, never slid down (main, 23 Dec). The pill used to travel 64dp DOWN while
                // it faded, and the gap between it and the tab bar is 33dp — so for the whole animation a live
                // button sat on the «الرئيسية» cell and swallowed its tap, which is exactly the report: tapping
                // home opened «اسأل رفيق». Scaling in place keeps the pill where the eye last saw it and never
                // crosses the bar.
                Modifier.graphicsLayer { scaleX = 1f - 0.35f * t; scaleY = 1f - 0.35f * t }.alpha(1f - t)
                    .size(eg.rafeeq.app.ui.EdgeClearance.FAB_TOUCH_DP.dp)
                    // The ripple is gone on purpose: the press state is the scale now (spec, press/release),
                    // and two press feedbacks on one button read as a stutter. Clickable stays for TalkBack.
                    .then(
                        // Gone means gone on the first frame, not 99% into the fade: a button that keeps taking
                        // taps while it disappears is a button over whatever is under it.
                        if (!shown) Modifier
                        else Modifier.clickable(interactionSource = interaction, indication = null, onClick = onClick)
                    )
                    // Hidden means gone for TalkBack too, not an invisible button.
                    .then(
                        if (!shown) Modifier.clearAndSetSemantics {}
                        else Modifier.semantics(mergeDescendants = true) {
                            contentDescription = HomeProfileChrome.tr("اسأل رفيق"); role = Role.Button
                        }
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.matchParentSize().border(2.dp, p.mint.copy(alpha = halo.value), CircleShape))
                Box(
                    Modifier.size(eg.rafeeq.app.ui.EdgeClearance.FAB_SIZE_DP.dp)
                        // Only the visual circle settles on touch; the 48dp touch target does not move.
                        .graphicsLayer { scaleX = press.value; scaleY = press.value }
                        .shadow(8.dp, CircleShape).clip(CircleShape)
                        .background(p.ink)
                        .border(1.dp, if (dark) p.mint else p.brandDeep, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(painterResource(R.drawable.ic_rafeeq_logo), null, Modifier.size(24.dp).border(2.dp, if (dark) p.night2 else Color.White, CircleShape).clip(CircleShape))
                }
            }
        }
    }
}

/**
 * The scroll offset of the screen on show, published by whoever owns that scroll
 * (ScreenScaffold, the trains list). The shell mounts the FAB outside every screen,
 * so it cannot read a scroll state directly - and it was mounted with a hard-coded
 * 0, which meant AskFabRule never saw a scroll on any screen but home: the FAB sat
 * over the trip times, «القيام: أي وقت» and «خيارات إضافية» on five screens. Every
 * screen resets it to 0 when it mounts, so the button shows at the top as Ahmed's
 * rule says.
 */
object FabScroll {
    val px = androidx.compose.runtime.mutableStateOf(0)
    /** Scroll range of the publishing screen; meaningful only while [known]. */
    val maxPx = androidx.compose.runtime.mutableStateOf(0)
    /**
     * True only while a screen that owns a plain scroll column (ScreenScaffold
     * with scroll = true) is composed and has published a measured range.
     * LazyColumn screens (products, services, trains) publish no range, so
     * the shell must not read a stale max from the previous screen and show
     * the button over their first card.
     */
    val known = androidx.compose.runtime.mutableStateOf(false)
    /** Identity of the publishing scroll state, so a leaving screen's
     *  dispose cannot clear the range its successor just published
     *  (tab Crossfade composes both briefly). */
    val owner = androidx.compose.runtime.mutableStateOf<Any?>(null)
}


/**
 * Shell-level Ask Rafeeq entry: the same circular #123F46 R button, physical
 * bottom-right, on every screen except the assistant sheet itself, any
 * screen with the keyboard open, and the first-run permissions intro.
 */
/** The bar's own measured height, or the fallback before it has been composed once. */
@Composable
private fun measuredTabBarDp(): androidx.compose.ui.unit.Dp {
    val density = androidx.compose.ui.platform.LocalDensity.current
    val px = eg.rafeeq.app.ui.EdgeClearance.TabBarMetrics.heightPx
    val dp = if (px > 0) with(density) { px.toDp().value } else eg.rafeeq.app.ui.EdgeClearance.TAB_BAR_HEIGHT_DP
    return eg.rafeeq.app.ui.EdgeClearance.fabBottomPaddingDp(dp).dp
}

@Composable
fun AskFabHost(services: eg.rafeeq.app.core.AppServices, hidden: Boolean, scrollVisible: Boolean = false) {
    var askOpen by remember { mutableStateOf(false) }
    val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
    // One rule for every screen (Ahmed, 21 Dec): visible at rest, gone on a scroll down, back on a scroll up,
    // and never on a timer. A screen whose content fits the viewport is "at rest" by definition, so it shows the
    // button too — the old "fits, so stay away" exception is removed; the bottom clearance keeps content above it.
    if (!hidden && !askOpen && imeBottom == 0) {
        AskFab(
            scrollPx = FabScroll.px.value, onClick = { askOpen = true },
            forceVisible = scrollVisible, scrollable = true,
            // The host's Box is the whole shell, and the tab bar is drawn inside it, so a pill aligned to the
            // bottom edge sat on the bar and covered «الرئيسية» on «حسابي» (main, 22 Dec, from the 475 account
            // frame). Home's pill stands 4dp above the bar inside the reserved band; this is the same place, so the
            // button is in one spot on every screen. AskFab already counts the nav inset once.
            modifier = Modifier.padding(
                end = 16.dp,
                bottom = measuredTabBarDp(),
            ),
        )
    }
    // The guide is read only when the assistant is opened, off the main
    // thread, and cached for the next open — never with the home screen,
    // and never parsed synchronously in composition.
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var cachedGuide by remember(ctx) { mutableStateOf<eg.rafeeq.app.assistant.AssistantData?>(null) }
    LaunchedEffect(askOpen, ctx) {
        if (askOpen && cachedGuide == null) {
            cachedGuide = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                fun asset(path: String) = try { ctx.assets.open(path).bufferedReader().use { it.readText() } } catch (e: Exception) { null }
                fun raw(id: Int) = try { ctx.resources.openRawResource(id).bufferedReader().use { it.readText() } } catch (e: Exception) { null }
                eg.rafeeq.app.assistant.AssistantDataLoader.build(
                    servicesJson = asset("data/services.json"),
                    schoolsJson = asset("data/schools.json"),
                    transitJson = raw(R.raw.transit_data)
                )
            }
        }
    }
    if (askOpen) {
        AskRafeeqModalSheet(services, cachedGuide, services.flags.healthFeatures) { askOpen = false }
    }
}

/**
 * The assistant as a real bottom sheet, anchored to the bottom edge with a
 * scrim and swipe-to-dismiss — not a transparent Dialog floating the sheet
 * in the middle of the screen. [AskRafeeqSheet] brings its own
 * ModalBottomSheet window, so it is called directly here; wrapping it in
 * another sheet would stack two scrims. A null [guide] is the home entry
 * still loading its directory: a plain loading sheet shows in place.
 */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
@Composable
fun AskRafeeqModalSheet(
    services: eg.rafeeq.app.core.AppServices,
    guide: eg.rafeeq.app.assistant.AssistantData?,
    health: Boolean,
    onClose: () -> Unit,
) {
    if (guide == null) {
        val sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true)
        androidx.compose.material3.ModalBottomSheet(
            onDismissRequest = onClose,
            sheetState = sheetState,
            windowInsets = WindowInsets.ime,
        ) {
            androidx.compose.material3.Text(HomeProfileChrome.tr("بنجهّز دليل رفيق…"), modifier = Modifier.padding(24.dp))
        }
    } else {
        eg.rafeeq.app.assistant.ui.AskRafeeqSheet(
            services = services,
            backend = remember(services) {
                eg.rafeeq.app.assistant.ui.HttpAiBackend(services.http) { services.auth.idToken() }
            },
            data = guide,
            health = health,
            onClose = onClose,
        )
    }
}
