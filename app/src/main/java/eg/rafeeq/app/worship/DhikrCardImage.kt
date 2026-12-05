package eg.rafeeq.app.worship

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import java.io.ByteArrayOutputStream

/**
 * The shareable dhikr card: legacy's «بطاقة الذكر (صورة)» (Worship.jsx:1398-1410) builds a PNG of the dhikr's
 * category, text, reference and count and hands it to the share sheet. This draws that card directly onto a
 * bitmap instead of rasterising a composable, so the same bytes come out on every device and the file can be
 * produced without a window.
 *
 * The card is 1080 wide (a share card, not a screen), and its height follows the wrapped body text, so a long
 * dhikr grows the card rather than being cut. The count line is the dhikr's own repeat count, which is what
 * legacy prints.
 */
object DhikrCardImage {

    const val WIDTH = 1080
    private const val PAD = 72
    private const val GAP = 28

    /** One dhikr as it should read on the card. */
    data class Spec(val cat: String, val text: String, val ref: String, val count: Int)

    private class Inks(val bg: Int, val ink: Int, val soft: Int, val accent: Int)

    private fun inks(dark: Boolean) = if (dark) {
        Inks(bg = 0xFF0F292D.toInt(), ink = 0xFFF4F7F6.toInt(), soft = 0xFF94A3B8.toInt(), accent = 0xFF7EDAC7.toInt())
    } else {
        Inks(bg = 0xFFFFFFFF.toInt(), ink = 0xFF172A2E.toInt(), soft = 0xFF475569.toInt(), accent = 0xFF0F766E.toInt())
    }

    /** The body layout, shared by the height calculation and the draw so the two can never disagree. */
    private fun body(text: String, typeface: Typeface, color: Int): StaticLayout {
        val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = 46f
            this.typeface = typeface
        }
        return StaticLayout.Builder.obtain(text, 0, text.length, paint, WIDTH - 2 * PAD)
            .setAlignment(Layout.Alignment.ALIGN_CENTER)
            .setLineSpacing(20f, 1f)
            .setIncludePad(false)
            .build()
    }

    fun height(spec: Spec, typeface: Typeface = Typeface.SANS_SERIF): Int {
        val bodyH = body(spec.text, typeface, 0).height
        // pad, title, gap, ref, gap, body, gap, footer, pad
        return PAD + 52 + GAP + 40 + GAP + bodyH + GAP + 34 + PAD
    }

    fun render(spec: Spec, dark: Boolean = false, typeface: Typeface = Typeface.SANS_SERIF): ByteArray {
        val c = inks(dark)
        val h = height(spec, typeface)
        val bmp = Bitmap.createBitmap(WIDTH, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(c.bg)

        val center = WIDTH / 2f
        var y = PAD.toFloat()

        fun draw(text: String, size: Float, color: Int, bold: Boolean, letterGap: Float = 0f) {
            val paint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                textSize = size
                this.typeface = if (bold) Typeface.create(typeface, Typeface.BOLD) else typeface
                textAlign = Paint.Align.CENTER
                if (letterGap > 0f) letterSpacing = letterGap
            }
            canvas.drawText(text, center, y + size, paint)
            y += size + letterGap.let { 0f }
        }

        // Category, then the reference, then the dhikr itself, then the count and the app name.
        draw(spec.cat, 44f, c.accent, bold = true)
        y += GAP
        draw(spec.ref, 32f, c.soft, bold = false)
        y += GAP

        val layout = body(spec.text, typeface, c.ink)
        canvas.save()
        canvas.translate(PAD.toFloat(), y)
        layout.draw(canvas)
        canvas.restore()
        y += layout.height + GAP

        draw("${repeatLabel(spec.count)} · رفيق", 30f, c.soft, bold = false)

        // A hairline above the footer, the same separation the in-app card uses.
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = c.soft; alpha = 60; strokeWidth = 2f }
        canvas.drawLine(PAD.toFloat(), h - PAD - 46f, (WIDTH - PAD).toFloat(), h - PAD - 46f, line)

        val out = ByteArrayOutputStream()
        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
        bmp.recycle()
        return out.toByteArray()
    }

    /**
     * The repeat count in Arabic words rather than a lone Latin digit inside Arabic copy: «تُقرأ مرة واحدة»,
     * «تُقرأ مرتين», «تُقرأ ٣ مرات». Digits are Arabic-Indic so they read as part of the sentence.
     */
    fun repeatLabel(count: Int): String = when {
        count <= 1 -> "تُقرأ مرة واحدة"
        count == 2 -> "تُقرأ مرتين"
        count in 3..10 -> "تُقرأ ${arabicDigits(count)} مرات"
        else -> "تُقرأ ${arabicDigits(count)} مرة"
    }

    private fun arabicDigits(n: Int): String = n.toString().map { c -> if (c.isDigit()) ('\u0660' + (c - '0')) else c }.joinToString("")

    /** The file name legacy uses, so a card saved from either build sorts together. */
    fun fileName(id: String): String = "rafeeq-dhikr-$id.png"
}
