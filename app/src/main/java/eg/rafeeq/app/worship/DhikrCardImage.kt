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
import eg.rafeeq.app.i18n.WorshipChrome

/**
 * The shareable dhikr card: legacy's «بطاقة الذكر (صورة)» (Worship.jsx:1398-1410), which is the devotional skin of
 * the studio card (`utils/studioCardImage.js:61-152` + `utils/familyCard.js:497-500`).
 *
 * It is a square 1080 card, not a screen: the dark devotional gradient, a double hairline border, the dhikr
 * centred in cream at whatever size makes it fit, the reference and repeat count under it, and the brand line at
 * the foot. Drawn straight onto a bitmap so the same bytes come out on every device.
 *
 * No domain and no corner-ornament icons on the card (Ahmed's video, 2026-12-14: the icons row and the
 * rafeeq-eg.pages.dev line sat over the dhikr). The wordmark alone carries the brand.
 */
object DhikrCardImage {

    const val WIDTH = 1080
    const val HEIGHT = 1080

    /** `kindColors.devotional` from studioCardImage.js:8. */
    const val START = 0xFF092E2D.toInt()
    const val END = 0xFF176457.toInt()
    const val INK = 0xFFFFF9E9.toInt()
    const val ACCENT = 0xFFD9BC7F.toInt()

    val BRAND get() = WorshipChrome.tr("رفيق | Rafeeq") + " • Google Play"

    private const val MARGIN = WIDTH * 0.12f
    private const val TEXT_WIDTH = WIDTH - 2 * MARGIN
    private const val BODY_AREA = HEIGHT - 265f
    private const val BODY_MAX = 86f
    private const val BODY_MIN = 30f
    private const val LINE_SPACING = 1.58f

    /** One dhikr as it should read on the card. The category is not printed on the card, as in legacy. */
    data class Spec(val cat: String, val text: String, val ref: String, val count: Int)

    /** `[ref, count>1 ? "N مرات" : ""].filter(Boolean).join(" · ")`, with Latin digits as legacy prints them. */
    fun attribution(ref: String, count: Int): String =
        listOfNotNull(ref.trim().takeIf { it.isNotEmpty() }, if (count > 1) WorshipChrome.tr("{count} مرات", mapOf("count" to (count))) else null)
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
        // The reference + repeat count under the dhikr (the file doc and
        // attribution() both promise it; render used to drop it entirely).
        val attributionText = attribution(spec.ref, spec.count)
        val attributionLayout = if (attributionText.isEmpty()) null else {
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                color = ACCENT
                textSize = 30f
                this.typeface = Typeface.create(typeface, Typeface.NORMAL)
            }
            StaticLayout.Builder.obtain(attributionText, 0, attributionText.length, paint, TEXT_WIDTH.toInt())
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setLineSpacing(0f, 1.25f)
                .setIncludePad(false)
                .build()
        }
        val attributionSpace = if (attributionLayout == null) 0f else attributionLayout.height + 28f

        // The dhikr itself: centred, cream, sized to fit the space the
        // attribution and footer leave.
        val body = bodyLayout(spec.text, typeface, INK, area = BODY_AREA - attributionSpace)
        val bodyHeight = body.height.toFloat()
        // Ordinary adhkar stay square. An unusually long sourced text/reference gets an
        // expanded image instead of clipping Arabic or overlapping the attribution.
        val contentArea = maxOf(BODY_AREA, bodyHeight + attributionSpace)
        val imageHeight = if (contentArea <= BODY_AREA) HEIGHT else kotlin.math.ceil(contentArea + 265f).toInt()
        val bmp = Bitmap.createBitmap(WIDTH, imageHeight, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, WIDTH.toFloat(), imageHeight.toFloat(), START, END, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, WIDTH.toFloat(), imageHeight.toFloat(), bg)
        val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 2f; color = ACCENT; alpha = (0.32f * 255).toInt()
        }
        canvas.drawRect(RectF(36f, 36f, WIDTH - 36f, imageHeight - 36f), frame)
        canvas.drawRect(RectF(47f, 47f, WIDTH - 47f, imageHeight - 47f), frame)
        val top = 88f + maxOf(0f, (contentArea - attributionSpace - bodyHeight) / 2f)
        canvas.save()
        canvas.translate(MARGIN, top)
        body.draw(canvas)
        canvas.restore()

        if (attributionLayout != null) {
            canvas.save()
            canvas.translate(MARGIN, top + bodyHeight + 28f)
            attributionLayout.draw(canvas)
            canvas.restore()
        }

        // The hairline, then the brand line alone at the right — no domain.
        val rule = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = ACCENT; alpha = (0.48f * 255).toInt(); strokeWidth = 2f
        }
        canvas.drawLine(MARGIN, imageHeight - 105f, WIDTH - MARGIN, imageHeight - 105f, rule)

        val brand = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK; textSize = 24f; textAlign = Paint.Align.RIGHT
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
        }
        canvas.drawText(BRAND, WIDTH - MARGIN, imageHeight - 66f, brand)

        val out = ByteArrayOutputStream()
        try {
            check(bmp.compress(Bitmap.CompressFormat.PNG, 100, out)) { "dhikr card PNG encode failed" }
            return out.toByteArray()
        } finally {
            bmp.recycle()
        }
    }

    /** The file name legacy uses, so a card saved from either build sorts together. */
    fun fileName(id: String): String =
        "rafeeq-dhikr-${id.replace(Regex("[^A-Za-z0-9-]"), "-")}.png"
}
