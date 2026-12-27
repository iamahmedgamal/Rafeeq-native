package eg.rafeeq.app.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.content.res.Configuration
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import kotlin.math.roundToInt

/** Android 12+ supplies actual dp sizes. Multiple sizes are handed back to the host as a responsive map,
 * preserving portrait/landscape selection rather than treating resize limits like one measured size. */
@Suppress("DEPRECATION")
internal fun widgetPlacedBounds(context: Context, options: Bundle?): List<WidgetBounds> {
    if (options == null) return emptyList()
    if (Build.VERSION.SDK_INT >= 31) {
        val sizes = options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
            .orEmpty().take(16).mapNotNull { size ->
                if (!size.width.isFinite() || !size.height.isFinite()) null
                else WidgetLayoutPolicy.valid(size.width.roundToInt(), size.height.roundToInt())
            }.distinct()
        if (sizes.isNotEmpty()) return sizes
    }
    val configuration = context.resources.configuration
    val landscape = configuration.orientation == Configuration.ORIENTATION_LANDSCAPE
    val minW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
    val maxW = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)
    val minH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT)
    val maxH = options.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT)
    val density = context.resources.displayMetrics.density
    if (WidgetLayoutPolicy.resizeBoundsOnly(minW, maxW, minH, maxH, density)) return emptyList()
    val placed = WidgetLayoutPolicy.legacy(
        if (landscape) maxW else minW, if (landscape) minH else maxH,
        density, configuration.screenWidthDp, configuration.screenHeightDp,
    )
    return listOfNotNull(placed)
}

/** Real host-reported dp first. Unknown bounds: responsive keys on API 31+, conservative compact legacy. */
internal fun responsiveWidgetViews(
    placed: List<WidgetBounds>, fallback: List<WidgetBounds>, legacyFallback: WidgetBounds,
    build: (WidgetBounds) -> RemoteViews,
): RemoteViews {
    if (placed.size == 1) return build(placed.first())
    if (Build.VERSION.SDK_INT >= 31) {
        val sizes = placed.ifEmpty { fallback }
        return RemoteViews(sizes.associate { SizeF(it.widthDp.toFloat(), it.heightDp.toFloat()) to build(it) })
    }
    return build(placed.firstOrNull() ?: legacyFallback)
}
