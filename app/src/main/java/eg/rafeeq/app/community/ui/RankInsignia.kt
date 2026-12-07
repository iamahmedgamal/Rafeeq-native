package eg.rafeeq.app.community.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.community.RankVisuals

/**
 * The five insignia as vector drawables in the app's own idiom - there is no bitmap anywhere in the app and
 * these do not become the first. The files are drawn by the design lead; until they land this file is the
 * reference that is waiting for them.
 */
private val ART = mapOf(
    "new" to R.drawable.community_rank_new,
    "active" to R.drawable.community_rank_active,
    "guide" to R.drawable.community_rank_guide,
    "expert" to R.drawable.community_rank_expert,
    "ambassador" to R.drawable.community_rank_ambassador,
)
private const val SHIELD = "M50 19L74 31v25c0 15-24 27-24 27S26 71 26 56V31z"

/** Port of RankInsignia.jsx. rankId must come from the user's verified tier, never from Pro status. Sheen plays once when composed. */
@Composable fun RankInsignia(rankId: String = "new", size: Dp = 24.dp, playToken: Any? = null) {
    val key = RankVisuals.key(rankId)
    val sheen = remember(key, playToken) { Animatable(0f) }
    LaunchedEffect(key, playToken) { sheen.snapTo(0f); sheen.animateTo(160f, tween(3000, easing = LinearEasing)) }
    Box(Modifier.size(size).semantics { contentDescription = RankVisuals.label(key) }) {
        Image(
            painter = painterResource(ART.getValue(key)),
            contentDescription = null,
            modifier = Modifier.fillMaxSize()
        )
        // The sheen is drawn over the art, in the same 116-unit space the legacy canvas used.
        Canvas(Modifier.fillMaxSize()) {
            val k = this.size.minDimension / 116f
            withTransform({ scale(k, k, Offset.Zero); translate(8f, 8f) }) {
                clipPath(PathParser().parsePathString(SHIELD).toPath()) {
                    val x = sheen.value
                    drawPath(
                        Path().apply { moveTo(-30f + x, 10f); relativeLineTo(25f, 0f); relativeLineTo(35f, 80f); relativeLineTo(-25f, 0f); close() },
                        Brush.horizontalGradient(
                            listOf(Color(0xFFFFF9DE).copy(alpha = 0f), Color(0xFFFFF9DE).copy(alpha = .55f), Color(0xFFFFF9DE).copy(alpha = 0f)),
                            startX = -30f + x, endX = 5f + x
                        )
                    )
                }
            }
        }
    }
}
