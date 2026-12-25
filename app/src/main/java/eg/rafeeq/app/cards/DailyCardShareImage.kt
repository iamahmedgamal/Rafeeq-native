package eg.rafeeq.app.cards

import android.content.ContentValues
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import android.os.Build
import android.provider.MediaStore
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream

/**
 * The daily card as a shareable image (Ahmed, 2026-12-14: cards for sharing/story).
 * Drawn straight onto a bitmap like [eg.rafeeq.app.worship.DhikrCardImage], in the
 * brand's calm Nile Night → Rafeeq Teal, with the kind label and attribution from
 * [DailyCardLabel] printed on the image itself — a shared dua still says it is a dua
 * from the Sunnah with its source, and a shared advice still says it is neither a
 * hadith nor an ayah, wherever the image travels.
 *
 * Two formats: [Format.STORY] 1080×1920 (text kept inside the story safe area, clear
 * of the reply box and profile row) and [Format.SQUARE] 1080×1080.
 */
object DailyCardShareImage {

    enum class Format(val width: Int, val height: Int, val suffix: String) {
        STORY(1080, 1920, "story"),
        SQUARE(1080, 1080, "square"),
    }

    // Brand kit: Nile Night, Rafeeq Teal, Mint, Porcelain. No yellow on the card.
    private const val START = 0xFF123F46.toInt()
    private const val END = 0xFF0F766E.toInt()
    private const val INK = 0xFFF4F7F6.toInt()
    private const val MINT = 0xFFBDE5D9.toInt()

    private const val HOST = "rafeeq-eg.pages.dev"
    private const val BRAND = "رفيق • Google Play"
    private const val MARGIN = 96f

    fun fileName(card: DailyCard, format: Format): String =
        "rafeeq-card-${card.id.replace(Regex("[^A-Za-z0-9-]"), "-")}-${format.suffix}.png"

    /** The card as words, for a share that has no room for a picture. */
    fun textFor(card: DailyCard): String =
        listOf(card.title, card.body, DailyCardLabel.attribution(card), HOST).joinToString("\n\n")

    /** Null when the complete text cannot be set legibly in this format; the caller shares the words instead. */
    fun render(card: DailyCard, format: Format, typeface: Typeface = Typeface.SANS_SERIF): ByteArray? {
        val w = format.width
        val h = format.height
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val bg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = LinearGradient(0f, 0f, 0f, h.toFloat(), START, END, Shader.TileMode.CLAMP)
        }
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), bg)

        // One hairline frame, mint at low alpha — quiet, not decoration competing with the text.
        val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 2f; color = MINT; alpha = (0.35f * 255).toInt()
        }
        canvas.drawRect(RectF(40f, 40f, w - 40f, h - 40f), frame)

        val textWidth = (w - 2 * MARGIN).toInt()
        // Story safe area: keep text clear of the top profile row and bottom reply box.
        val top = if (format == Format.STORY) 270f else 84f
        // Entire footer is within the story safe area as well (not hidden by reply controls).
        val footerY = if (format == Format.STORY) h - 346f else h - 72f
        val bottom = footerY - 104f

        var y = top
        y += drawCentered(canvas, DailyCardLabel.kindLabel(card), 40f, MINT, typeface, bold = true, width = textWidth, y = y)
        y += 24f
        y += drawCenteredFitted(canvas, card.title, 62f, 186f, INK, typeface, textWidth, y)
        y += 28f

        // Body at the largest size that fits the space the attribution + footer leave.
        val attribution = DailyCardLabel.attribution(card)
        val attributionLayout = layout(attribution, 34f, typeface, MINT, textWidth, bold = false)
        val bodyArea = bottom - y - attributionLayout.height - 36f
        // Never force a minimum area larger than the remaining space. If a square cannot fit
        // the complete text legibly, the caller can share the Story format instead.
        val body = bodyLayout(card.body, typeface, textWidth, bodyArea)
        if (body == null) {
            // Clipping scripture is never an option, and neither is a dead end: the caller shares the text.
            bmp.recycle()
            return null
        }
        canvas.save()
        canvas.translate(MARGIN, y + maxOf(0f, (bodyArea - body.height) / 2f))
        body.draw(canvas)
        canvas.restore()

        canvas.save()
        canvas.translate(MARGIN, bottom - attributionLayout.height)
        attributionLayout.draw(canvas)
        canvas.restore()

        // Footer: brand at the right (RTL start), host at the left.
        val rule = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = MINT; alpha = (0.45f * 255).toInt(); strokeWidth = 2f
        }
        canvas.drawLine(MARGIN, footerY - 70f, w - MARGIN, footerY - 70f, rule)
        val brand = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = INK; textSize = 30f; textAlign = Paint.Align.RIGHT
            this.typeface = Typeface.create(typeface, Typeface.BOLD)
        }
        canvas.drawText(BRAND, w - MARGIN, footerY - 18f, brand)
        val host = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = MINT; textSize = 26f; textAlign = Paint.Align.LEFT
            this.typeface = Typeface.create(typeface, Typeface.NORMAL)
        }
        canvas.drawText(HOST, MARGIN, footerY - 18f, host)

        val out = ByteArrayOutputStream()
        return try {
            check(bmp.compress(Bitmap.CompressFormat.PNG, 100, out))
            out.toByteArray()
        } finally {
            bmp.recycle()
        }
    }

    private fun layout(text: String, size: Float, typeface: Typeface, color: Int, width: Int, bold: Boolean): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            this.typeface = Typeface.create(typeface, if (bold) Typeface.BOLD else Typeface.NORMAL)
        }
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, 1.5f)
            .setIncludePad(false)
            .build()
    }

    private fun drawCentered(
        canvas: Canvas, text: String, size: Float, color: Int,
        typeface: Typeface, bold: Boolean, width: Int, y: Float,
    ): Float {
        val l = layout(text, size, typeface, color, width, bold)
        canvas.save()
        canvas.translate(MARGIN, y)
        l.draw(canvas)
        canvas.restore()
        return l.height.toFloat()
    }

    /** Draws [text] centred, shrinking it until its block fits [maxHeight]. */
    private fun drawCenteredFitted(
        canvas: Canvas, text: String, startSize: Float, maxHeight: Float,
        color: Int, typeface: Typeface, width: Int, y: Float,
    ): Float {
        var size = startSize
        var l = layout(text, size, typeface, color, width, bold = true)
        while (l.height > maxHeight && size > 24f) {
            size -= 2f
            l = layout(text, size, typeface, color, width, bold = true)
        }
        canvas.save()
        canvas.translate(MARGIN, y)
        l.draw(canvas)
        canvas.restore()
        return l.height.toFloat()
    }

    /** Largest body size whose wrapped block fits [area]; long duas shrink, never truncate. */
    private fun bodyLayout(text: String, typeface: Typeface, width: Int, area: Float): StaticLayout? {
        if (area <= 0f) return null
        var size = 72f
        while (size >= 24f) {
            val l = layout(text, size, typeface, INK, width, bold = true)
            if (l.height <= area) return l
            size -= 2f
        }
        return null
    }

    /**
     * Save the card image to the gallery (Pictures/Rafeeq) via MediaStore — no storage
     * permission on Android 10+. Older Android returns false; the caller tells the user
     * to share instead and save from the share sheet. The manifest is outside this
     * lane's scope, so no legacy WRITE_EXTERNAL_STORAGE is requested here.
     */
    suspend fun saveToGallery(context: Context, card: DailyCard, format: Format): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
        return withContext(Dispatchers.IO) {
            runCatching {
                val bytes = render(card, format) ?: return@runCatching false
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName(card, format))
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "Pictures/Rafeeq")
                    put(MediaStore.Images.Media.IS_PENDING, 1)
                }
                val resolver = context.contentResolver
                val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                    ?: return@runCatching false
                var published = false
                try {
                    checkNotNull(resolver.openOutputStream(uri)).use { it.write(bytes) }
                    values.clear()
                    values.put(MediaStore.Images.Media.IS_PENDING, 0)
                    published = resolver.update(uri, values, null, null) > 0
                    published
                } finally {
                    if (!published) runCatching { resolver.delete(uri, null, null) }
                }
            }.getOrDefault(false)
        }
    }
}
