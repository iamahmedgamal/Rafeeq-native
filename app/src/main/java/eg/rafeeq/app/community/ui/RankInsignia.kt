package eg.rafeeq.app.community.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import eg.rafeeq.app.R
import eg.rafeeq.app.community.RankSvg
import eg.rafeeq.app.community.RankVisuals

private val RAW = mapOf("new" to R.raw.community_rank_new, "active" to R.raw.community_rank_active, "guide" to R.raw.community_rank_guide, "expert" to R.raw.community_rank_expert, "ambassador" to R.raw.community_rank_ambassador)
private const val SHIELD = "M50 19L74 31v25c0 15-24 27-24 27S26 71 26 56V31z"

private fun color(s: String?): Color? = when {
    s == null || s == "none" -> null
    s.startsWith("#") && s.length == 4 -> Color(("0xFF" + s.substring(1).map { "$it$it" }.joinToString("")).removePrefix("0x").toLong(16) or 0xFF000000)
    s.startsWith("#") -> Color(s.substring(1).toLong(16) or 0xFF000000)
    else -> null
}

/** Port of RankInsignia.jsx. rankId must come from the user's verified tier, never from Pro status. Sheen plays once when composed. */
@Composable fun RankInsignia(rankId: String = "new", size: Dp = 24.dp, playToken: Any? = null) {
    val key = RankVisuals.key(rankId)
    val ctx = LocalContext.current
    val shapes = remember(key) { RankSvg.parse(ctx.resources.openRawResource(RAW.getValue(key)).bufferedReader().use { it.readText() }) }
    val sheen = remember(key, playToken) { Animatable(0f) }
    LaunchedEffect(key, playToken) { sheen.snapTo(0f); sheen.animateTo(160f, tween(3000, easing = LinearEasing)) }
    Canvas(Modifier.size(size).semantics { contentDescription = RankVisuals.label(key) }) {
        val k = this.size.minDimension / 116f
        withTransform({ scale(k, k, Offset.Zero); translate(8f, 8f) }) {
            shapes.forEach { s ->
                val path = if (s.d != null) PathParser().parsePathString(s.d).toPath() else Path().apply { addOval(androidx.compose.ui.geometry.Rect(Offset((s.cx - s.r).toFloat(), (s.cy - s.r).toFloat()), androidx.compose.ui.geometry.Size((2 * s.r).toFloat(), (2 * s.r).toFloat()))) }
                if (s.fill == "url(#m)") {
                    val b = path.getBounds()
                    drawPath(path, Brush.linearGradient(listOf(Color.White.copy(alpha = .42f), Color.White.copy(alpha = 0f), Color(0xFF123F46).copy(alpha = .28f)), start = Offset(b.left, b.top), end = Offset(b.right, b.bottom)))
                } else color(s.fill)?.let { drawPath(path, it) }
                color(s.stroke)?.let { drawPath(path, it.copy(alpha = s.strokeOpacity.toFloat()), style = Stroke(s.strokeWidth.toFloat(), cap = if (s.round) StrokeCap.Round else StrokeCap.Butt, join = StrokeJoin.Round.takeIf { s.round } ?: StrokeJoin.Miter)) }
            }
            clipPath(PathParser().parsePathString(SHIELD).toPath()) {
                val x = sheen.value
                drawPath(Path().apply { moveTo(-30f + x, 10f); relativeLineTo(25f, 0f); relativeLineTo(35f, 80f); relativeLineTo(-25f, 0f); close() },
                    Brush.horizontalGradient(listOf(Color(0xFFFFF9DE).copy(alpha = 0f), Color(0xFFFFF9DE).copy(alpha = .55f), Color(0xFFFFF9DE).copy(alpha = 0f)), startX = -30f + x, endX = 5f + x))
            }
        }
    }
}
