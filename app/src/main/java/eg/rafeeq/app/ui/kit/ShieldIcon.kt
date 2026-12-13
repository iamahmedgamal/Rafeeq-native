package eg.rafeeq.app.ui.kit

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * The shield with a plus inside it, drawn rather than imported.
 *
 * Legacy uses lucide's ShieldPlus beside the emergency card title. This build carries no icon dependency and
 * cannot add one offline, so the shape is a path: the outline is the classic shield (square shoulders, sides that
 * taper to a point) and the plus sits in the upper half, where lucide puts it.
 */
@Composable
fun ShieldPlusIcon(
    color: Color,
    modifier: Modifier = Modifier,
    size: Dp = 18.dp,
    stroke: Dp = 1.6.dp
) {
    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val path = Path().apply {
            moveTo(w * 0.5f, h * 0.04f)
            lineTo(w * 0.94f, h * 0.22f)
            lineTo(w * 0.94f, h * 0.52f)
            quadraticBezierTo(w * 0.94f, h * 0.82f, w * 0.5f, h * 0.96f)
            quadraticBezierTo(w * 0.06f, h * 0.82f, w * 0.06f, h * 0.52f)
            lineTo(w * 0.06f, h * 0.22f)
            close()
        }
        drawPath(path, color = color, style = Stroke(width = stroke.toPx()))
        // The plus: a cross in the upper half, arms about a sixth of the shield wide.
        val cx = w * 0.5f
        val cy = h * 0.42f
        val arm = w * 0.15f
        drawLine(color, Offset(cx - arm, cy), Offset(cx + arm, cy), strokeWidth = stroke.toPx())
        drawLine(color, Offset(cx, cy - arm), Offset(cx, cy + arm), strokeWidth = stroke.toPx())
    }
}
