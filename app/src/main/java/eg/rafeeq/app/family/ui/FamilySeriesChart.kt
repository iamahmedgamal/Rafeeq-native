package eg.rafeeq.app.family.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import eg.rafeeq.app.family.FamilyChartGeometry

/** A dated or ordered observation. Points must be supplied oldest/first to newest/last. */
data class FamilySeriesPoint(
    val id: String,
    val value: Double,
    val label: String
)

/**
 * Shared Compose chart renderer for بيتك. A single observation draws no connecting line; it can show its
 * report reference band and measured point without implying a time trend. [minimumSpan] is domain-specific:
 * fever callers use 2.0°C, while report ranges use their printed span.
 */
@Composable
internal fun FamilySeriesChart(
    points: List<FamilySeriesPoint>,
    accent: Color,
    guide: Color,
    modifier: Modifier = Modifier,
    minimumSpan: Double,
    referenceRange: ClosedFloatingPointRange<Double>? = null,
    height: androidx.compose.ui.unit.Dp = 76.dp
) {
    if (points.isEmpty()) return
    val domainValues = buildList {
        points.forEach { add(it.value) }
        referenceRange?.let { add(it.start); add(it.endInclusive) }
    }
    val domain = FamilyChartGeometry.domain(domainValues, minimumSpan) ?: return
    val rangeStart = referenceRange?.let { FamilyChartGeometry.fraction(it.start, domain) }
    val rangeEnd = referenceRange?.let { FamilyChartGeometry.fraction(it.endInclusive, domain) }
    val validPoints = points.mapNotNull { point ->
        FamilyChartGeometry.fraction(point.value, domain)?.let { point to it }
    }
    if (validPoints.isEmpty()) return

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Canvas(Modifier.fillMaxWidth().height(height)) {
            val left = 7.dp.toPx()
            val right = (size.width - 7.dp.toPx()).coerceAtLeast(left + 1f)
            val top = 7.dp.toPx()
            val bottom = (size.height - 7.dp.toPx()).coerceAtLeast(top + 1f)
            val plotHeight = bottom - top

            // Three quiet horizontal guides, matching the weight-chart family treatment.
            for ((fraction, dashed) in listOf(0.22f to true, 0.50f to true, 0.78f to false)) {
                val y = top + plotHeight * fraction
                drawLine(
                    color = guide,
                    start = Offset(left, y),
                    end = Offset(right, y),
                    strokeWidth = 1.dp.toPx(),
                    pathEffect = if (dashed) PathEffect.dashPathEffect(floatArrayOf(3.dp.toPx(), 3.dp.toPx())) else null
                )
            }

            // A report's own reference interval is a band, not a diagnosis or a cross-date comparison.
            if (rangeStart != null && rangeEnd != null) {
                val yTop = bottom - maxOf(rangeStart, rangeEnd) * plotHeight
                val yBottom = bottom - minOf(rangeStart, rangeEnd) * plotHeight
                drawRect(
                    color = accent.copy(alpha = 0.13f),
                    topLeft = Offset(left, yTop),
                    size = androidx.compose.ui.geometry.Size(right - left, (yBottom - yTop).coerceAtLeast(1.dp.toPx()))
                )
            }

            val coordinates = validPoints.mapIndexed { index, (_, yFraction) ->
                Offset(
                    x = left + (right - left) * FamilyChartGeometry.xFraction(index, validPoints.size),
                    y = bottom - yFraction * plotHeight
                )
            }
            if (coordinates.size >= 2) {
                val path = Path().apply {
                    coordinates.forEachIndexed { index, point ->
                        if (index == 0) moveTo(point.x, point.y) else lineTo(point.x, point.y)
                    }
                }
                drawPath(path, accent, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
            coordinates.forEach { point ->
                drawCircle(accent, radius = 4.dp.toPx(), center = point)
                drawCircle(guide, radius = 4.dp.toPx(), center = point, style = Stroke(width = 1.dp.toPx()))
            }
        }

        // Canvas x=0 is physically left; force labels to the same direction in an RTL parent.
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(0.dp)) {
                validPoints.forEach { (point, _) ->
                    Text(
                        point.label,
                        modifier = Modifier.weight(1f),
                        fontSize = 12.sp,
                        color = guide,
                        textAlign = TextAlign.Center,
                        maxLines = 1
                    )
                }
            }
        }
    }
}
