package eg.rafeeq.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.util.LruCache
import android.util.TypedValue
import android.widget.RemoteViews
import eg.rafeeq.app.R
import kotlin.math.ceil
import kotlin.math.max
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
        // The layout's height is ascent + descent, and an Arabic glyph reaches past both: the dots of ي sit above the
        // ascent and the tails of ر and ن below the descent. A bitmap cut to the layout's box lost them - «افتراضى»
        // came out without its dots and with its tails sliced (Claude's review of the R4 frames, 27 Dec 2026). The
        // ink box decides the fit and the bitmap's height now; the layout only supplies the line breaks.
        val ink = Rect()
        fun measureInk() {
            ink.setEmpty()
            for (i in 0 until built.lineCount) {
                val start = built.getLineStart(i)
                val end = built.getLineEnd(i)
                if (end <= start) continue
                val line = Rect()
                paint.getTextBounds(text, start, end, line)
                // getTextBounds measures against a baseline at y=0, so a line's box has to be moved onto its own
                // baseline before the union means anything. Without this a two-line label looked fine (the union
                // was one line's overshoot, and ink.bottom - built.height came out negative) while its last line
                // still lost its tail (build review, 27 Dec 2026).
                line.offset(0, built.getLineBaseline(i))
                ink.union(line)
            }
        }
        measureInk()
        while (paint.textSize > 8 * metrics.density &&
            (built.lineCount > maxLines || built.width > maxW || built.height > maxH ||
                ink.width() > maxW || ink.height() > maxH)) {
            paint.textSize -= metrics.density / 2
            built = layout()
            measureInk()
        }
        val padTop = max(0, -ink.top).toFloat()
        val padBottom = max(0, ink.bottom - built.height).toFloat()
        val contentW = max(built.width, ink.width()).toFloat().coerceAtLeast(1f)
        val contentH = (built.height + padTop + padBottom).coerceAtLeast(1f)
        // Last resort for very long text: scale the whole drawing.
        val scale = min(1f, min(maxW / contentW, maxH / contentH))
        val out = Bitmap.createBitmap(ceil(contentW * scale).toInt().coerceAtLeast(1),
            ceil(contentH * scale).toInt().coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        out.density = metrics.densityDpi
        Canvas(out).apply { scale(scale, scale); translate(0f, padTop); built.draw(this) }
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
            // The next prayer's name is gold on every theme (main, 28 Dec 2026). On the light card the gold has to
            // carry a 12sp name, so it is the deepest gold that still reads as gold: #8A5F10 measures 5.10:1 on
            // #FAF3E3. #F4C562 is 1.46:1 there and #A9761A is 3.59:1, and the old #7F5007 was an amber that read as
            // the same ink as the other rows - which is why the row was not distinguishable at all.
            else -> CardInk("light", 0xFF123F46.toInt(), 0xFF355350.toInt(), 0xFF8A5F10.toInt())
        }
    }
}
