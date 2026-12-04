package eg.rafeeq.app.vault

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import android.util.Base64
import java.io.ByteArrayOutputStream
import kotlin.math.min

/**
 * One document as a printable PDF: an A4 page per stored image, each scaled to fit with its aspect kept.
 * The web app builds the same thing with jsPDF; this uses the platform PdfDocument, so no extra dependency.
 */
object VaultPdf {
    private const val A4_WIDTH = 595
    private const val A4_HEIGHT = 842
    private const val MARGIN = 24

    fun buildPdf(pages: List<Bitmap>): ByteArray? {
        if (pages.isEmpty()) return null
        val document = PdfDocument()
        try {
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { isFilterBitmap = true }
            pages.forEachIndexed { index, page ->
                val info = PdfDocument.PageInfo.Builder(A4_WIDTH, A4_HEIGHT, index + 1).create()
                val pdfPage = document.startPage(info)
                val canvas: Canvas = pdfPage.canvas
                canvas.drawColor(Color.WHITE)
                val box = RectF(MARGIN.toFloat(), MARGIN.toFloat(), (A4_WIDTH - MARGIN).toFloat(), (A4_HEIGHT - MARGIN).toFloat())
                val scale = min(box.width() / page.width, box.height() / page.height)
                val width = page.width * scale
                val height = page.height * scale
                val left = box.left + (box.width() - width) / 2f
                val top = box.top + (box.height() - height) / 2f
                canvas.drawBitmap(page, null, Rect(left.toInt(), top.toInt(), (left + width).toInt(), (top + height).toInt()), paint)
                document.finishPage(pdfPage)
            }
            val out = ByteArrayOutputStream()
            document.writeTo(out)
            return out.toByteArray()
        } catch (e: Exception) {
            return null
        } finally {
            document.close()
        }
    }

    fun base64Pdf(pages: List<Bitmap>): String? = buildPdf(pages)?.let { Base64.encodeToString(it, Base64.NO_WRAP) }

    /** The legacy file name: rafeeq-<title>-<ISO date>.pdf, with the title reduced to safe characters. */
    fun fileName(title: String?, dateKey: String): String {
        val safe = (title ?: "").trim().replace(Regex("[\\\\/:*?\"<>|\\s]+"), "-").trim('-').take(40)
        return if (safe.isEmpty()) "rafeeq-document-$dateKey.pdf" else "rafeeq-$safe-$dateKey.pdf"
    }
}
