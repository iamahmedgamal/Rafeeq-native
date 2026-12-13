package eg.rafeeq.app.ui.home

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

/**
 * Lucide icons drawn with a stroke width the caller picks. Legacy thickens the active tab's icon, 2.3 against 1.8
 * (App.jsx:1539), and a vector drawable's stroke is fixed in the file, so the tab bar builds its icons from the same
 * path data at the width it needs. Geometry is lucide's: 24x24 viewport, round caps and joins, no fill.
 */
object LucideStroke {

    /** Legacy: strokeWidth={active?2.3:1.8} on the nav icon. */
    fun strokeFor(active: Boolean): Float = if (active) 2.3f else 1.8f

    fun icon(paths: List<String>, strokeWidth: Float, tint: Color): ImageVector {
        val builder = ImageVector.Builder(
            defaultWidth = 24.dp, defaultHeight = 24.dp, viewportWidth = 24f, viewportHeight = 24f
        )
        paths.forEach { d ->
            builder.addPath(
                pathData = PathParser().parsePathString(d).toNodes(),
                fill = null,
                stroke = SolidColor(tint),
                strokeLineWidth = strokeWidth,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round
            )
        }
        return builder.build()
    }
}
