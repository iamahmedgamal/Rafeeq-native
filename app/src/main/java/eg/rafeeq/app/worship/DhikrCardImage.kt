package eg.rafeeq.app.worship

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.ByteArrayOutputStream

/**
 * The shareable dhikr card: legacy's «بطاقة الذكر (صورة)» (Worship.jsx:1398-1410), which is the devotional skin of
 * the studio card (`utils/studioCardImage.js:61-152` + `utils/familyCard.js:497-500`).
 *
 * It is a square 1080 card, not a screen: the dark devotional gradient, a double hairline border with the four
 * corner ornaments, the dhikr centred in cream at whatever size makes it fit, the reference and repeat count under
 * it, and the brand line at the foot. Drawn straight onto a bitmap so the same bytes come out on every device.
 *
 * One departure from legacy, because this build has no web assets: legacy puts its `/icon.svg` mark beside the
 * footer wordmark and there is no raster mark in this build, so the wordmark stands alone; the host line is the site
 * host as a constant rather than read from the page's location.
 */
object DhikrCardImage {

    const val WIDTH = 1080
    const val HEIGHT = 1080

    /** `kindColors.devotional` from studioCardImage.js:8. */
    const val START = 0xFF092E2D.toInt()
    const val END = 0xFF176457.toInt()
    const val INK = 0xFFFFF9E9.toInt()
    const val ACCENT = 0xFFD9BC7F.toInt()

    /** SITE_HOST from the web build (site/siteOrigin.js). */
    const val HOST = "rafeeq-eg.pages.dev"
    const val BRAND = "رفيق | Rafeeq"

    private const val MARGIN = WIDTH * 0.12f
    private const val TEXT_WIDTH = WIDTH - 2 * MARGIN
    private const val BODY_AREA = HEIGHT - 265f
    private const val BODY_MAX = 86f
    private const val BODY_MIN = 18f
    private const val LINE_SPACING = 1.58f

    /** One dhikr as it should read on the card. The category is not printed on the card, as in legacy. */
    data class Spec(val cat: String, val text: String, val ref: String, val count: Int)

    /** `[ref, count>1 ? "N مرات" : ""].filter(Boolean).join(" · ")`, with Latin digits as legacy prints them. */
    fun attribution(ref: String, count: Int): String =
        listOfNotNull(ref.trim().takeIf { it.isNotEmpty() }, if (count > 1) "$count مرات" else null)
            .joinToString(" · ")

    /**
     * The body layout at the largest size that fits: legacy walks from 86 down by 2 and takes the first size whose
     * wrapped block is no taller than the space it has (`block()` in studioCardImage.js:33-42). Shared by the
     * measuring and the drawing so the two cannot disagree.
     */
    fun bodyLayout(text: String, typeface: Typeface, color: Int, width: Int = TEXT_WIDTH.toInt(), area: Float = BODY_AREA): StaticLayout {
        var size = BODY_MAX
        while (size > BODY_MIN) {
            val l = layout(text, size, typeface, color, width)
            if (l.height <= area) return l
            size -= 2f
        }
        return layout(text, BODY_MIN, typeface, color, width)
    }

    private fun layout(text: String, size: Float, typeface: Typeface, color: Int, width: Int): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
        }
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, LINE_SPACING)
            .setIncludePad(false)
            .build()
    }

    fun render(spec: Spec, typeface: Typeface = Typeface.SANS_SERIF): ByteArray {
        val bmp = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        // The gradient runs corner to corner, as legacy's does.
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), START, END, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), HEIGHT.toFloat(), bg)

        // Double border and the four corner ornaments, accent at 32%.
        val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 2f; color = ACCENT; alpha = (0.32f * 255).toInt()
        }
        canvas.drawRect(RectF(36f, 36f, WIDTH - 36f, HEIGHT - 36f), frame)
        canvas.drawRect(RectF(47f, 47f, WIDTH - 47f, HEIGHT - 47f), frame)
        val ornament = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 2f; color = ACCENT; alpha = (0.32f * 255).toInt()
        }
        for (cx in listOf(95f, WIDTH - 95f)) for (cy in listOf(95f, HEIGHT - 95f)) {
            canvas.save()
            canvas.translate(cx, cy)
            repeat(2) {
                canvas.rotate(45f)
                canvas.drawRect(-22f, -22f, 22f, 22f, ornament)
            }
            canvas.restore()
        }

        // The dhikr itself: centred, cream, sized to fit the space the footer leaves.
        val body = bodyLayout(spec.text, typeface, INK)
        val bodyHeight = body.height.toFloat()
        val top = 88f + maxOf(0f, (BODY_AREA - bodyHeight) / 2f)
        canvas.save()
        canvas.translate(MARGIN, top)
        body.draw(canvas)
        canvas.restore()

        // Reference and count under the block, kept clear of the footer band.
        val source = attribution(spec.ref, spec.count)
        if (source.isNotEmpty()) {
            val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = INK; textSize = 22f; textAlign = Paint.Align.CENTER
                this.typeface = Typeface.create(typeface, Typeface.NORMAL)
            }
            val y = minOf(HEIGHT - 134f, top + bodyHeight + 33f)
            canvas.drawText(source, WIDTH / 2f, y, p)
        }

        // The hairline, then the brand line: mark at the right, host at the left.
        val rule = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ACCENT; alpha = (0.48f * 255).toInt(); strokeWidth = 2f
        }
        canvas.drawLine(MARGIN, HEIGHT - 105f, WIDTH - MARGIN, HEIGHT - 105f, rule)

        val brand = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK; textSize = 24f; textAlign = Paint.Align.RIGHT
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
        }
        canvas.drawText(BRAND, WIDTH - MARGIN - 55f, HEIGHT - 66f, brand)
        val host = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK; textSize = 20f; textAlign = Paint.Align.LEFT
            this.typeface = Typeface.create(typeface, Typeface.NORMAL)
        }
        canvas.drawText(HOST, MARGIN, HEIGHT - 66f, host)

        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        return out.toByteArray()
    }

    /** The file name legacy uses, so a card saved from either build sorts together. */
    fun fileName(id: String): String = "rafeeq-dhikr-$id.png"
}
