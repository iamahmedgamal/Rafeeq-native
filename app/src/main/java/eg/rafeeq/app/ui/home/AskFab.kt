package eg.rafeeq.app.ui.home

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import eg.rafeeq.app.R
import eg.rafeeq.app.ui.theme.LocalIsDark
import eg.rafeeq.app.ui.theme.LocalRafeeq
import kotlinx.coroutines.delay

/** AiAssistant.jsx:34-35,59,140-146. Hidden while within 150dp of the top, and for 500 ms after every scroll event. */
object AskFabRule {
    const val NEAR_TOP_DP = 150
    const val SCROLL_QUIET_MS = 500L
    fun hidden(scrollDp: Float, scrolling: Boolean) = scrollDp < NEAR_TOP_DP || scrolling
}

/**
 * Icon-only 56dp circle: nile (brand in dark), 28dp logo with a 2dp ring (white / night-2), shadow-lg.
 * Placed bottom 84dp (+ nav inset) and physical right 12dp, even in RTL (legacy `right-3`, not `end`).
 * Slides down 64dp and fades out when hidden; not clickable while hidden. Accessible name «اسأل رفيق».
 * Item 8 (2026-12-09): a slow pulse ring draws the eye to the assistant, like the web's rf-fab-pulse.
 */
@Composable
fun AskFab(scrollPx: Int, onClick: () -> Unit = {}, forceVisible: Boolean? = null) {
    val p = LocalRafeeq.current
    val dark = LocalIsDark.current
    val density = LocalDensity.current
    var scrolling by remember { mutableStateOf(false) }
    LaunchedEffect(scrollPx) { scrolling = true; delay(AskFabRule.SCROLL_QUIET_MS); scrolling = false }
    val hidden = forceVisible?.not() ?: AskFabRule.hidden(scrollPx / density.density, scrolling)
    val t by animateFloatAsState(if (hidden) 1f else 0f, tween(200), label = "askfab")
    // The pulse is a scale + fade loop on a ring behind the button; it runs only while the button is shown.
    val pulse = rememberInfiniteTransition(label = "askfab-pulse")
    val pulseScale by pulse.animateFloat(1f, 1.45f, infiniteRepeatable(tween(1600), RepeatMode.Restart), label = "askfab-pulse-scale")
    val pulseAlpha by pulse.animateFloat(0.45f, 0f, infiniteRepeatable(tween(1600), RepeatMode.Restart), label = "askfab-pulse-alpha")
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
        Box(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.navigationBars), contentAlignment = Alignment.BottomEnd) {
            Box(
                Modifier.padding(bottom = 84.dp, end = 12.dp)
                    .graphicsLayer { translationY = 64.dp.toPx() * t }.alpha(1f - t)
                    .shadow(8.dp, CircleShape).size(56.dp).clip(CircleShape).background(if (dark) p.brand else p.nile)
                    .then(if (hidden && t > .99f) Modifier else Modifier.clickable(onClick = onClick))
                    .semantics { contentDescription = "اسأل رفيق"; role = Role.Button },
                contentAlignment = Alignment.Center
            ) {
                if (!hidden) Box(Modifier.size(56.dp).graphicsLayer { scaleX = pulseScale; scaleY = pulseScale; alpha = pulseAlpha }.border(2.dp, if (dark) p.mint else p.brand, CircleShape))
                Image(painterResource(R.drawable.ic_rafeeq_logo), null, Modifier.size(28.dp).border(2.dp, if (dark) p.night2 else Color.White, CircleShape).clip(CircleShape))
            }
        }
    }
}

