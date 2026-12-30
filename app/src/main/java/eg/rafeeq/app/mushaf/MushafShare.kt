package eg.rafeeq.app.mushaf

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.core.content.res.ResourcesCompat
import eg.rafeeq.app.R
import eg.rafeeq.app.i18n.WorshipChrome
import eg.rafeeq.app.share.ShareCards
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

/** Only actual selected verses. Never truncate scripture to fit a card. */
internal object MushafShare {
    private fun activity(ctx: Context): Activity? {
        var c = ctx
        repeat(16) {
            if (c is Activity) return (c as Activity).takeUnless { it.isFinishing || it.isDestroyed }
            val next = (c as? ContextWrapper)?.baseContext ?: return null
            if (next === c) return null
            c = next
        }
        return null
    }

    private fun launch(ctx: Context, send: Intent) {
        try {
            val owner = activity(ctx)
            val chooser = Intent.createChooser(send, WorshipChrome.tr("مشاركة الآية"))
            if (owner == null) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            if (send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0) {
                chooser.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            (owner ?: ctx.applicationContext).startActivity(chooser)
        } catch (e: RuntimeException) {
            // No false assertion that other apps are unavailable. Do not log scripture or URIs.
            runCatching { android.util.Log.w("MushafShare", "chooser failed: ${e.javaClass.simpleName}") }
            Toast.makeText(ctx, WorshipChrome.tr("تعذر فتح المشاركة. جرّب تاني أو استخدم نسخ الآية."), Toast.LENGTH_LONG).show()
        }
    }

    fun text(ctx: Context, text: String) {
        if (text.isBlank()) return
        launch(ctx, Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        })
    }

    private fun render(ctx: Context, verses: List<MushafAyahinfo.PageAyah>): Bitmap? {
        if (verses.isEmpty() || verses.any { it.text.isBlank() || it.surahNameAr.isBlank() ||
                    it.sura !in 1..114 || it.numberInSurah < 1 }) return null
        val quranFont = ResourcesCompat.getFont(ctx, R.font.amiri_quran) ?: return null
        val labelFont = ResourcesCompat.getFont(ctx, R.font.alexandria_ar_500) ?: return null
        val width = 1080
        val pad = 90
        val ink = Color.parseColor("#183D38")
        val versePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; typeface = quranFont; textSize = 66f }
        val labelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { color = ink; typeface = labelFont; textSize = 32f }
        fun layout(value: String, paint: TextPaint, rtl: Boolean): StaticLayout =
            StaticLayout.Builder.obtain(value, 0, value.length, paint, width - pad * 2)
                .setAlignment(Layout.Alignment.ALIGN_CENTER)
                .setTextDirection(if (rtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.FIRSTSTRONG_LTR)
                .setIncludePad(true).setLineSpacing(10f, 1.25f).build()
        val blocks = verses.flatMap {
            listOf(layout(it.text, versePaint, true), layout("سورة ${it.surahNameAr.removePrefix("سورة ").trim()} · آية ${it.numberInSurah}", labelPaint, true))
        }
        // Bound memory, never ellipsize or silently omit a verse. Long ranges can share plain text.
        // Identity frame (30 Dec 2026): the mark and the wordmark on top, the gold dot as the one ornament, the
        // store line with a small mark at the foot. The page stays porcelain, as the Mushaf reads.
        val header = 72
        val footer = 150
        val height = 2L * pad + header + 60 + blocks.sumOf { it.height.toLong() + 38 } + footer
        if (height > 7200L) return null
        val bmp = Bitmap.createBitmap(width, height.toInt(), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        canvas.drawColor(Color.parseColor("#F7F8F4"))
        val frame = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = 2f; color = Color.parseColor("#D8E3DE") }
        canvas.drawRoundRect(android.graphics.RectF(36f, 36f, width - 36f, height - 36f), 36f, 36f, frame)
        var y = pad.toFloat()
        val logo = androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.ic_rafeeq_logo_light)
        val word = androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.rafeeq_wordmark)?.mutate()
        val wordH = (header * 0.62f).toInt()
        val wordW = (wordH * 268f / 143f).toInt()
        val left = (width - (header + 20 + wordW)) / 2
        logo?.setBounds(left + wordW + 20, y.toInt(), left + wordW + 20 + header, y.toInt() + header); logo?.draw(canvas)
        word?.setTint(ink); word?.setBounds(left, (y + (header - wordH) / 2f).toInt(), left + wordW, (y + (header + wordH) / 2f).toInt()); word?.draw(canvas)
        y += header + 60
        blocks.forEach { block ->
            canvas.save(); canvas.translate(pad.toFloat(), y); block.draw(canvas); canvas.restore()
            y += block.height + 38
        }
        val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#90B3A7"); strokeWidth = 2f }
        val cx = width / 2f
        canvas.drawLine(cx - 90f, y, cx - 22f, y, line)
        canvas.drawLine(cx + 22f, y, cx + 90f, y, line)
        canvas.drawCircle(cx, y, 9f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#E0A526") })
        y += 56
        val brand = "رفيق · على Google Play"
        val brandW = labelPaint.measureText(brand)
        val brandLine = StaticLayout.Builder.obtain(brand, 0, brand.length, labelPaint, kotlin.math.ceil(brandW).toInt() + 2)
            .setTextDirection(TextDirectionHeuristics.RTL).setIncludePad(false).build()
        val small = 44
        val rowLeft = (width - (brandW + 14 + small)) / 2f
        canvas.save(); canvas.translate(rowLeft, y); brandLine.draw(canvas); canvas.restore()
        androidx.core.content.ContextCompat.getDrawable(ctx, R.drawable.ic_rafeeq_logo_light)?.let { d ->
            val top = (y + brandLine.height / 2f - small / 2f).toInt()
            d.setBounds((rowLeft + brandW + 14).toInt(), top, (rowLeft + brandW + 14 + small).toInt(), top + small); d.draw(canvas)
        }
        return bmp
    }

    suspend fun image(ctx: Context, verses: List<MushafAyahinfo.PageAyah>) {
        val uri = try {
            withContext(Dispatchers.IO) {
                val bmp = render(ctx, verses) ?: return@withContext null
                try {
                    val dir = File(ctx.cacheDir, "shared")
                    if (!dir.exists() && !dir.mkdirs()) return@withContext null
                    // Unique file; another share cannot overwrite the image already handed to another app.
                    val file = File.createTempFile("mushaf-ayah-", ".png", dir)
                    try {
                        if (!file.outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }) {
                            file.delete()
                            return@withContext null
                        }
                        FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
                    } catch (e: Exception) { file.delete(); throw e }
                } finally { bmp.recycle() }
            }
        } catch (e: CancellationException) { throw e }
        catch (e: Exception) { null }
        if (uri == null) {
            Toast.makeText(ctx, WorshipChrome.tr("تعذر تجهيز الصورة. تقدر تشارك النص أو تنسخه."), Toast.LENGTH_LONG).show()
            return
        }
        launch(ctx, Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri("Ayah", uri)
            putExtra(Intent.EXTRA_TEXT, selectionShareText(verses, verses.indices) + "\n" + ShareCards.DOWNLOAD_URL)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        })
    }
}
