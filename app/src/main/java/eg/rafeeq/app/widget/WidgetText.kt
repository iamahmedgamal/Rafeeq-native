package eg.rafeeq.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import android.util.TypedValue
import android.widget.RemoteViews
import eg.rafeeq.app.R
import kotlin.math.ceil
import kotlin.math.min

/** App widgets ignore app fonts, so Alexandria text is drawn here, in the app process. */
internal object WidgetText {
    // Returning the same instance for the same text lets RemoteViews send it once across size variants.
    private val cache = LruCache<String, Bitmap>(80)

    /** Shrinks until it fits; never cuts and never ellipsizes. */
    fun bitmap(context: Context, text: CharSequence, sizeSp: Float, bold: Boolean, color: Int,
               maxWidthDp: Float, maxHeightDp: Float, maxLines: Int = 1): Bitmap {
        val metrics = context.resources.displayMetrics
        val spans = (text as? android.text.Spanned)?.let { s -> s.getSpans(0, s.length, Any::class.java).size } ?: 0
        val key = "$text|$spans|$sizeSp|$bold|$color|$maxWidthDp|$maxHeightDp|$maxLines|${context.resources.configuration.fontScale}|${metrics.densityDpi}"
        cache.get(key)?.let { return it }
        val maxW = (maxWidthDp * metrics.density).toInt().coerceAtLeast(1)
        val maxH = (maxHeightDp * metrics.density).toInt().coerceAtLeast(1)
        val paint = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            typeface = runCatching {
                androidx.core.content.res.ResourcesCompat.getFont(context, if (bold) R.font.alexandria_ar_700 else R.font.alexandria_ar_400)
            }.getOrDefault(Typeface.DEFAULT)
            textSize = TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, sizeSp, metrics)
        }
        fun layout(): StaticLayout {
            val wanted = ceil(Layout.getDesiredWidth(text, paint)).toInt().coerceAtLeast(1)
            val width = if (maxLines == 1) wanted else min(wanted, maxW)
            return StaticLayout.Builder.obtain(text, 0, text.length, paint, width).setIncludePad(false).build()
        }
        var built = layout()
        while (paint.textSize > 8 * metrics.density &&
            (built.lineCount > maxLines || built.width > maxW || built.height > maxH)) {
            paint.textSize -= metrics.density / 2
            built = layout()
        }
        // Last resort for very long text: scale the whole drawing.
        val scale = min(1f, min(maxW.toFloat() / built.width, maxH.toFloat() / built.height))
        val out = Bitmap.createBitmap(ceil(built.width * scale).toInt().coerceAtLeast(1),
            ceil(built.height * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        out.density = metrics.densityDpi
        Canvas(out).apply { scale(scale, scale); built.draw(this) }
        cache.put(key, out)
        return out
    }
}

internal fun RemoteViews.text(context: Context, id: Int, text: CharSequence, sp: Float, bold: Boolean,
                              color: Int, maxW: Float, maxH: Float, lines: Int = 1) {
    if (text.isBlank()) { setViewVisibility(id, android.view.View.GONE); return }
    setViewVisibility(id, android.view.View.VISIBLE)
    setImageViewBitmap(id, WidgetText.bitmap(context, text, sp, bold, color, maxW, maxH, lines))
    setContentDescription(id, text.toString())
}

internal class CardInk(val theme: String, val main: Int, val sub: Int, val accent: Int) {
    companion object {
        fun of(p: WidgetPalette) = when {
            p.amoled -> CardInk("amoled", -1, 0xFFC9DAD6.toInt(), 0xFFF4C562.toInt())
            p.dark -> CardInk("dark", -1, 0xFFD5E8E3.toInt(), 0xFFF4C562.toInt())
            else -> CardInk("light", 0xFF123F46.toInt(), 0xFF355350.toInt(), 0xFF7F5007.toInt())
        }
    }
}
