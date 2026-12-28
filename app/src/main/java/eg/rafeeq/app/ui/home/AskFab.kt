package eg.rafeeq.app.ui.home

import androidx.compose.ui.platform.LocalContext

import eg.rafeeq.app.i18n.HomeProfileChrome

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
import eg.rafeeq.app.ui.kit.rememberMotionEnvironment
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq

/**
 * Single floating R rule: visible on arrival/rest, hide after 24dp of
 * downward scroll, return on 24dp upward scroll or returning to the top.
 * Small events accumulate; no timed auto-return.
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
private fun AskFab(
    shown: Boolean,
    scrollPulse: Int,
    entryKey: Any,
    openService: ((String) -> Unit)? = null, allowExpenses: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val environment = rememberMotionEnvironment()
    val reduceMotion = eg.rafeeq.app.ui.kit.RafeeqMotion.reduced()
    val quiet = reduceMotion || environment.powerSave || !environment.resumed || environment.touchExploration
    val interaction = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val halo = remember { androidx.compose.animation.core.Animatable(0f) }
    val press = remember { androidx.compose.animation.core.Animatable(1f) }
    val entryScroll = remember(entryKey) { scrollPulse }
    var attentionPlayed by remember(entryKey) { mutableStateOf(false) }
    val breathing = eg.rafeeq.app.ui.kit.MotionPolicy.attentionAllowed(
        shown, attentionPlayed, pressed || scrollPulse != entryScroll,
        quiet || environment.touchExploration,
    )
    // One halo on an untouched route entry, never a timed return after scroll.
    // Cancellation clears the halo; changing screens cannot replay the old one.
    LaunchedEffect(entryKey, shown, quiet, pressed, scrollPulse) {
        halo.snapTo(0f)
        if (pressed || scrollPulse != entryScroll || quiet || environment.touchExploration) {
            attentionPlayed = true
            return@LaunchedEffect
        }
        if (!breathing) return@LaunchedEffect
        kotlinx.coroutines.delay(1_200)
        // Record before starting, so keyboard/sheet/lifecycle cancellation cannot replay it.
        attentionPlayed = true
        halo.animateTo(.70f, tween(550, easing = androidx.compose.animation.core.CubicBezierEasing(.37f, 0f, .63f, 1f)))
        halo.animateTo(0f, tween(750, easing = androidx.compose.animation.core.CubicBezierEasing(.37f, 0f, .63f, 1f)))
    }
    val pressEase = androidx.compose.animation.core.CubicBezierEasing(.22f, 1f, .36f, 1f)
    LaunchedEffect(pressed, quiet) {
        if (quiet) press.snapTo(1f)
        else press.animateTo(if (pressed) .96f else 1f, tween(if (pressed) 100 else 130, easing = pressEase))
    }
    val visibility = remember { androidx.compose.animation.core.Animatable(if (shown) 0f else 1f) }
    LaunchedEffect(shown, quiet) {
        val target = if (shown) 0f else 1f
        if (quiet) visibility.snapTo(target)
        else visibility.animateTo(target, tween(200, easing = pressEase))
    }
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        // The caller is already inside the Scaffold content padding. Physical
        // right is deliberate in both languages; the touch target never moves.
        Box(
            Modifier.fillMaxSize().then(modifier),
            contentAlignment = Alignment.BottomEnd,
        ) {
            // 48dp touch target; the 44dp visual circle is centred in it.
            Box(
                // Hidden where it stands, never slid down (main, 23 Dec). The pill used to travel 64dp DOWN while
                // it faded, and the gap between it and the tab bar is 33dp — so for the whole animation a live
                // button sat on the «الرئيسية» cell and swallowed its tap, which is exactly the report: tapping
                // home opened «اسأل رفيق». Fading in place keeps the pill where the eye last saw it and never
                // crosses the bar.
                Modifier.alpha(1f - visibility.value)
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
@Composable
fun AskFabHost(
    services: eg.rafeeq.app.core.AppServices,
    hidden: Boolean,
    scrollVisible: Boolean,
    scrollPulse: Int,
    entryKey: Any,
) {
    var askOpen by remember(entryKey) { mutableStateOf(false) }
    var consumedTap by remember { mutableLongStateOf(AskPill.tap) }
    // Legacy home callback is a nonce; consume only new requests, never open
    // a closed assistant merely because Home was re-entered.
    LaunchedEffect(AskPill.tap) {
        val requested = AskPill.tap
        if (requested != consumedTap) {
            consumedTap = requested
            if (!hidden) askOpen = true
        }
    }
    LaunchedEffect(hidden) { if (hidden) askOpen = false }
    val imeOpen = WindowInsets.ime.getBottom(LocalDensity.current) > 0
    AskFab(
        shown = !hidden && !askOpen && !imeOpen && scrollVisible,
        scrollPulse = scrollPulse,
        entryKey = entryKey,
        onClick = { askOpen = true },
        modifier = Modifier.padding(end = 16.dp, bottom = eg.rafeeq.app.ui.EdgeClearance.FAB_GAP_DP.dp),
    )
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
        AskRafeeqModalSheet(services, cachedGuide, services.flags.healthFeatures, openService, allowExpenses) { askOpen = false }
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
    openService: ((String) -> Unit)? = null, allowExpenses: Boolean = true,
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
                eg.rafeeq.app.assistant.ui.HttpAiBackend(services.http, signedIn = { services.auth.user != null }) { services.auth.idToken() }
            },
            data = guide,
            health = health,
            onClose = onClose, openService = openService, allowExpenses = allowExpenses,
        )
    }
}
