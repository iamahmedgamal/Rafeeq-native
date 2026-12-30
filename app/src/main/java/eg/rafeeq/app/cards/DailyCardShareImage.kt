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
 * Drawn straight onto a bitmap in the Rafeeq identity (redesigned 30 Dec 2026: the mark and the wordmark on top,
 * Alexandria, the gold dot as the one ornament, the store line at the foot), with the kind label and attribution from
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

    // Rafeeq identity (redesign 30 Dec 2026): Nile Night ground, porcelain words, mint for labels, the brass/gold
    // dot of the logo as the one ornament. Alexandria for every word except an ayah, which is set in Amiri Quran.
    private const val TOP = 0xFF0B2E33.toInt()
    private const val MID = 0xFF123F46.toInt()
    private const val END = 0xFF0E5A55.toInt()
    private const val INK = 0xFFF7F8F4.toInt()
    private const val MINT = 0xFF7EDAC7.toInt()
    private const val GOLD = 0xFFF4B942.toInt()

    private const val HOST = "rafeeq-eg.pages.dev"
    private const val BRAND = "رفيق · على Google Play"
    private const val MARGIN = 104f

    fun fileName(card: DailyCard, format: Format): String =
        "rafeeq-card-${card.id.replace(Regex("[^A-Za-z0-9-]"), "-")}-${format.suffix}.png"

    /** The card as words, for a share that has no room for a picture. */
    fun textFor(card: DailyCard): String =
        listOf(card.title, card.body, attributionOf(card), HOST).joinToString("\n\n")

    /** The published card's own source line when it has one (DailyCard.attribution), else DailyCardLabel's rule. */
    fun attributionOf(card: DailyCard): String = card.attribution?.takeIf { it.isNotBlank() } ?: DailyCardLabel.attribution(card)

    /** The brand's faces, loaded once from the APK; the system sans when there is no context (unit tests). */
    private class Faces(val regular: Typeface, val semi: Typeface, val bold: Typeface, val quran: Typeface)

    private fun faces(context: Context?, fallback: Typeface): Faces {
        if (context == null) return Faces(fallback, fallback, Typeface.create(fallback, Typeface.BOLD), fallback)
        fun f(id: Int) = runCatching { androidx.core.content.res.ResourcesCompat.getFont(context, id) }.getOrNull() ?: fallback
        return Faces(f(eg.rafeeq.app.R.font.alexandria_ar_400), f(eg.rafeeq.app.R.font.alexandria_ar_600),
            f(eg.rafeeq.app.R.font.alexandria_ar_700), f(eg.rafeeq.app.R.font.amiri_quran))
    }

    /** Null when the complete text cannot be set legibly in this format; the caller shares the words instead. */
    fun render(card: DailyCard, format: Format, context: Context? = null, typeface: Typeface = Typeface.SANS_SERIF): ByteArray? {
        val w = format.width
        val h = format.height
        val story = format == Format.STORY
        val fx = faces(context, typeface)
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        // Ground: three-stop Nile gradient, and one soft mint glow behind the header so it is not a flat slab.
        canvas.drawRect(0f, 0f, w.toFloat(), h.toFloat(), Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, h.toFloat(), intArrayOf(TOP, MID, END), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        })
        canvas.drawCircle(w * 0.78f, h * 0.06f, w * 0.7f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            shader = android.graphics.RadialGradient(w * 0.78f, h * 0.06f, w * 0.7f,
                intArrayOf(0x267EDAC7, 0x007EDAC7), null, Shader.TileMode.CLAMP)
        })

        val textWidth = (w - 2 * MARGIN).toInt()
        // Story safe area: clear of the profile row on top and the reply box at the bottom.
        val headerY = if (story) 250f else 84f
        val footerY = if (story) h - 330f else h - 96f

        // Header: the mark and the wordmark, side by side, centred. Small: the words are the subject.
        val mark = if (story) 76 else 60
        var y = headerY
        if (context != null) {
            val logo = androidx.core.content.ContextCompat.getDrawable(context, eg.rafeeq.app.R.drawable.ic_rafeeq_logo_dark)
            val word = androidx.core.content.ContextCompat.getDrawable(context, eg.rafeeq.app.R.drawable.rafeeq_wordmark)?.mutate()
            val wordH = (mark * 0.62f).toInt()
            val wordW = (wordH * 268f / 143f).toInt()
            val gap = 22
            val total = mark + gap + wordW
            val left = ((w - total) / 2f).toInt()
            // RTL reading order: the mark on the right, the word on its left.
            logo?.setBounds(left + wordW + gap, y.toInt(), left + total, y.toInt() + mark)
            logo?.draw(canvas)
            word?.setTint(INK)
            word?.setBounds(left, (y + (mark - wordH) / 2f).toInt(), left + wordW, (y + (mark + wordH) / 2f).toInt())
            word?.draw(canvas)
        }
        y += mark + if (story) 120f else 48f

        // The kind as a pill: what this is travels with the image (a dua from the Sunnah, an ayah, an advice).
        val kind = DailyCardLabel.kindLabel(card)
        val pillPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = MINT; textSize = 32f; this.typeface = fx.semi }
        val pillW = pillPaint.measureText(kind) + 64f
        val pillH = 64f
        val pill = RectF((w - pillW) / 2f, y, (w + pillW) / 2f, y + pillH)
        canvas.drawRoundRect(pill, pillH / 2, pillH / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x1F7EDAC7 })
        canvas.drawRoundRect(pill, pillH / 2, pillH / 2, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE; strokeWidth = 2f; color = 0x807EDAC7.toInt()
        })
        pillPaint.textAlign = Paint.Align.CENTER
        canvas.drawText(kind, w / 2f, pill.centerY() - (pillPaint.descent() + pillPaint.ascent()) / 2f, pillPaint)
        y += pillH + 40f

        y += drawCenteredFitted(canvas, card.title, if (story) 60f else 52f, 180f, INK, fx.bold, textWidth, y)
        y += 28f
        // The one ornament: a short hairline, the gold dot, a short hairline.
        val orn = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = 0x66F7F8F4; strokeWidth = 2f }
        canvas.drawLine(w / 2f - 90f, y, w / 2f - 22f, y, orn)
        canvas.drawLine(w / 2f + 22f, y, w / 2f + 90f, y, orn)
        canvas.drawCircle(w / 2f, y, 9f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = GOLD })
        y += 44f

        val attribution = attributionOf(card)
        val attributionLayout = layout(attribution, 32f, fx.regular, MINT, textWidth)
        val bottom = footerY - 72f
        val bodyArea = bottom - y - attributionLayout.height - 36f
        val bodyFace = if (card.kind == "devotional") fx.quran else fx.semi
        val body = bodyLayout(card.body, bodyFace, textWidth, bodyArea, ayah = card.kind == "devotional")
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

        // Footer: a hairline, then the store line centred with a small mark - where to get it, nothing else.
        canvas.drawLine(MARGIN, footerY - 40f, w - MARGIN, footerY - 40f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x40F7F8F4; strokeWidth = 2f
        })
        val brand = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = INK; textSize = 30f; this.typeface = fx.semi }
        val brandW = brand.measureText(BRAND)
        val small = 44
        val rowW = brandW + 16f + small
        val rowLeft = (w - rowW) / 2f
        val baseline = footerY + 30f
        // Arabic with a Latin name in it: laid out right-to-left, or «Google Play» would lead the line.
        val brandLine = StaticLayout.Builder.obtain(BRAND, 0, BRAND.length, brand, kotlin.math.ceil(brandW).toInt() + 2)
            .setTextDirection(android.text.TextDirectionHeuristics.RTL).setIncludePad(false).build()
        canvas.save()
        canvas.translate(rowLeft, baseline - brandLine.getLineBaseline(0))
        brandLine.draw(canvas)
        canvas.restore()
        if (context != null) {
            androidx.core.content.ContextCompat.getDrawable(context, eg.rafeeq.app.R.drawable.ic_rafeeq_logo_dark)?.let { d ->
                val top = (baseline - 15f - small / 2f).toInt()
                d.setBounds((rowLeft + brandW + 16f).toInt(), top, (rowLeft + rowW).toInt(), top + small)
                d.draw(canvas)
            }
        }

        val out = ByteArrayOutputStream()
        return try {
            check(bmp.compress(Bitmap.CompressFormat.PNG, 100, out))
            out.toByteArray()
        } finally {
            bmp.recycle()
        }
    }

    private fun layout(text: String, size: Float, face: Typeface, color: Int, width: Int, spacing: Float = 1.5f): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            typeface = face
        }
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(0f, spacing)
            .setIncludePad(false)
            .build()
    }

    /** Draws [text] centred, shrinking it until its block fits [maxHeight]. */
    private fun drawCenteredFitted(
        canvas: Canvas, text: String, startSize: Float, maxHeight: Float,
        color: Int, face: Typeface, width: Int, y: Float,
    ): Float {
        var size = startSize
        var l = layout(text, size, face, color, width)
        while (l.height > maxHeight && size > 24f) {
            size -= 2f
            l = layout(text, size, face, color, width)
        }
        canvas.save()
        canvas.translate(MARGIN, y)
        l.draw(canvas)
        canvas.restore()
        return l.height.toFloat()
    }

    /** Largest body size whose wrapped block fits [area]; long duas shrink, never truncate. */
    private fun bodyLayout(text: String, face: Typeface, width: Int, area: Float, ayah: Boolean): StaticLayout? {
        if (area <= 0f) return null
        // Amiri Quran carries tall marks above and below the line, so an ayah gets more room between lines.
        val spacing = if (ayah) 1.75f else 1.55f
        var size = if (ayah) 76f else 66f
        while (size >= 24f) {
            val l = layout(text, size, face, INK, width, spacing)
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
                val bytes = render(card, format, context) ?: return@runCatching false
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
