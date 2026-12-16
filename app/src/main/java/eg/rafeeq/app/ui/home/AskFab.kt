package eg.rafeeq.app.ui.home

import eg.rafeeq.app.i18n.HomeProfileChrome
import eg.rafeeq.app.i18n.Strings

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
 * Labelled pill «اسأل رفيق» with the R mark (Ahmed 17 Dec: must read as
 * tappable; name allowed; permanent pulse not needed). 48dp tall, nile,
 * physical right 12dp even in RTL. Home bottom clearance reserves
 * offset+48+gap so it never covers the last tile row.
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
        // If the FAB moves into a Scaffold-padded shell, drop this padding
        // or the nav inset double-counts and the FAB floats a bar too high.
        Box(
            Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars)
                .padding(bottom = eg.rafeeq.app.ui.EdgeClearance.FAB_BOTTOM_OFFSET_DP.dp, end = 12.dp),
            contentAlignment = Alignment.BottomEnd,
        ) {
            // Ahmed 17 Dec: the entry must read as tappable and say what it
            // is — a labelled pill «اسأل رفيق» with the R mark, no permanent
            // pulse. At least 48dp tall (touch target above the 44 floor,
            // growing with enlarged font instead of clipping the label);
            // bottom clearance reserves offset+48+gap so it never covers
            // content. The pill sits physical-right (the LTR box above),
            // but its insides follow the language like the web pill: mark
            // on the start side, label after it.
            CompositionLocalProvider(
                LocalLayoutDirection provides if (Strings.lang == "en") LayoutDirection.Ltr else LayoutDirection.Rtl
            ) {
                Row(
                    Modifier.graphicsLayer { translationY = 64.dp.toPx() * t }.alpha(1f - t)
                        .shadow(8.dp, RoundedCornerShape(24.dp)).heightIn(min = 48.dp)
                        .clip(RoundedCornerShape(24.dp)).background(Color(0xFF123F46))
                        .border(1.dp, if (dark) p.mint else Color(0xFF0F766E), RoundedCornerShape(24.dp))
                        .then(if (!shown && t > .99f) Modifier else Modifier.clickable(onClick = onClick))
                        // Hidden means gone for TalkBack too, not an invisible
                        // button; shown merges mark+label into one button node.
                        .then(
                            if (!shown) Modifier.clearAndSetSemantics {}
                            else Modifier.semantics(mergeDescendants = true) {
                                contentDescription = HomeProfileChrome.tr("اسأل رفيق"); role = Role.Button
                            }
                        )
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Image(painterResource(R.drawable.ic_rafeeq_logo), null, Modifier.size(24.dp).border(2.dp, if (dark) p.night2 else Color.White, CircleShape).clip(CircleShape))
                    Text(HomeProfileChrome.tr("اسأل رفيق"), color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

/**
 * Shell-level Ask Rafeeq entry: the same labelled #123F46 pill, physical
 * bottom-right, on every screen except the assistant sheet itself, any
 * screen with the keyboard open, and the first-run permissions intro.
 */
@Composable
fun AskFabHost(services: eg.rafeeq.app.core.AppServices, hidden: Boolean, scrollVisible: Boolean = true) {
    var askOpen by remember { mutableStateOf(false) }
    val imeBottom = WindowInsets.ime.getBottom(LocalDensity.current)
    if (!hidden && !askOpen && imeBottom == 0) {
        AskFab(scrollPx = 0, onClick = { askOpen = true }, forceVisible = scrollVisible)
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
