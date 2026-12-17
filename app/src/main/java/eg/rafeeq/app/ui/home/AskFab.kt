package eg.rafeeq.app.ui.home

import androidx.compose.ui.platform.LocalContext

import eg.rafeeq.app.i18n.HomeProfileChrome

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.saveable.rememberSaveable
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
 * Ahmed's FAB rule: 44dp, physical right, low; SHOW at the top, hide on
 * scroll DOWN, show on scroll UP (not merely on stop). Pure state machine
 * below so the rule is unit-tested, not eyeballed.
 */
object AskFabRule {
    const val NEAR_TOP_DP = 24f
    const val DELTA_DP = 8f

    /** Next visibility given previous state, current scroll offset and the delta since last event. */
    fun nextVisible(previous: Boolean, scrollDp: Float, deltaDp: Float): Boolean = when {
        scrollDp <= NEAR_TOP_DP -> true
        deltaDp > DELTA_DP -> false
        deltaDp < -DELTA_DP -> true
        else -> previous
    }
}

/**
 * Ahmed's recorded decision (7 Dec, confirmed 13 Dec): a circular R-logo
 * button — 44dp visual circle centred in a 48dp touch target, nile,
 * physical right 12dp even in RTL, low. No text pill. Accessible name
 * «اسأل رفيق». Bottom clearance reserves offset+48+gap = 164.
 */
@Composable
fun AskFab(scrollPx: Int, onClick: () -> Unit = {}, forceVisible: Boolean? = null) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val density = LocalDensity.current
    var visible by rememberSaveable { mutableStateOf(true) }
    var lastScrollPx by rememberSaveable { mutableStateOf(scrollPx) }
    LaunchedEffect(scrollPx) {
        val deltaDp = (scrollPx - lastScrollPx) / density.density
        visible = AskFabRule.nextVisible(visible, scrollPx / density.density, deltaDp)
        lastScrollPx = scrollPx
        // Ahmed 17 Dec: hide while scrolling down, come back when the
        // scroll stops (or at the top) — no permanent pulse to find it by,
        // the label itself says what it is.
        kotlinx.coroutines.delay(600)
        visible = true
    }
    val shown = forceVisible ?: visible
    val t by animateFloatAsState(if (shown) 0f else 1f, tween(200), label = "askfab")
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        // Nav inset counted once here (tab bar counts its own); offset math
        // and the gap over the tab bar live in EdgeClearance, unit-tested.
        val pinned = if (eg.rafeeq.app.BuildConfig.DEBUG) {
            val prefs = LocalContext.current.getSharedPreferences("rafeeq_local", android.content.Context.MODE_PRIVATE)
            if (prefs.contains("rfq_fab_lift")) prefs.getInt("rfq_fab_lift", 0) else -1
        } else -1
        val lift = if (pinned >= 0) pinned else FabLift.dp.value
        Box(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = (eg.rafeeq.app.ui.EdgeClearance.FAB_BOTTOM_OFFSET_DP + lift).dp, end = 12.dp),
            contentAlignment = Alignment.BottomEnd,
        ) {
            // 48dp touch target; the 44dp visual circle is centred in it.
            Box(
                Modifier.graphicsLayer { translationY = 64.dp.toPx() * t }.alpha(1f - t)
                    .size(eg.rafeeq.app.ui.EdgeClearance.FAB_TOUCH_DP.dp)
                    .then(if (!shown && t > .99f) Modifier else Modifier.clickable(onClick = onClick))
                    // Hidden means gone for TalkBack too, not an invisible button.
                    .then(
                        if (!shown) Modifier.clearAndSetSemantics {}
                        else Modifier.semantics(mergeDescendants = true) {
                            contentDescription = HomeProfileChrome.tr("اسأل رفيق"); role = Role.Button
                        }
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier.size(eg.rafeeq.app.ui.EdgeClearance.FAB_SIZE_DP.dp)
                        .shadow(8.dp, CircleShape).clip(CircleShape)
                        .background(Color(0xFF123F46))
                        .border(1.dp, if (dark) p.mint else Color(0xFF0F766E), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Image(painterResource(R.drawable.ic_rafeeq_logo), null, Modifier.size(22.dp).border(2.dp, if (dark) p.night2 else Color.White, CircleShape).clip(CircleShape))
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
object FabScroll { val px = androidx.compose.runtime.mutableStateOf(0) }

/**
 * How far a screen lifts the FAB while it is on show. Muse (2026-12-17): on «الاشتراك» the
 * button sat under the FAB's right end, and the same on «حسابي»'s privacy row — she chose to
 * raise the button over the row rather than inset the content. A screen sets this on mount and
 * clears it on leave, so every other screen keeps Ahmed's 44dp / right / low position.
 * A DEBUG build can pin the lift through the store (`rfq_fab_lift`, 0 = no lift) so the same
 * hash can be photographed before and after; release always uses the screen's own value.
 */
object FabLift { val dp = androidx.compose.runtime.mutableStateOf(0) }

/**
 * Shell-level Ask Rafeeq entry: the same circular #123F46 R button, physical
 * bottom-right, on every screen except the assistant sheet itself, any
 * screen with the keyboard open, and the first-run permissions intro.
 */
@Composable
fun AskFabHost(services: eg.rafeeq.app.core.AppServices, hidden: Boolean, scrollVisible: Boolean = true) {
    var askOpen by remember { mutableStateOf(false) }
    val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
    if (!hidden && !askOpen && imeBottom == 0) {
        AskFab(scrollPx = FabScroll.px.value, onClick = { askOpen = true }, forceVisible = scrollVisible)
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
