package eg.rafeeq.app.expenses

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.ByteArrayOutputStream

/**
 * The monthly report as a real PDF page, the native answer to the web app's printReport().
 * ExpensesReport decides the figures, ExpensesExport.reportLines decides what the report says,
 * and this draws those lines: A4 portrait, right-aligned Arabic, amounts on the left margin.
 *
 * The platform PdfDocument draws Arabic through the system shaper, so no font, no library and no
 * WebView is added for this file.
 */
object ExpensesPdf {
    private const val W = 595
    private const val H = 842
    private const val M = 28f

    private fun paint(size: Float, color: Int, bold: Boolean, align: Paint.Align) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = size
        this.color = color
        typeface = Typeface.create("sans-serif", if (bold) Typeface.BOLD else Typeface.NORMAL)
        textAlign = align
    }

    /** Null when the platform refuses to build the document; the caller shows «مقدرتش أجهز الملف.». */
    fun build(data: ExpensesReport.ReportData, labels: ExpensesExport.Labels): ByteArray? {
        val lines = ExpensesExport.reportLines(data, labels)
        val document = PdfDocument()
        try {
            val ink = Color.parseColor("#123F46")
            val muted = Color.parseColor("#5B6B70")
            val brand = Color.parseColor("#0F5C54")
            val paints = mapOf(
                ExpensesExport.Style.TITLE to paint(19f, brand, true, Paint.Align.RIGHT),
                ExpensesExport.Style.SECTION to paint(14f, brand, true, Paint.Align.RIGHT),
                ExpensesExport.Style.BOLD to paint(14f, ink, true, Paint.Align.RIGHT),
                ExpensesExport.Style.BODY to paint(12f, ink, false, Paint.Align.RIGHT),
                ExpensesExport.Style.MUTED to paint(11f, muted, false, Paint.Align.RIGHT),
            )
            val amountPaint = paint(12f, ink, false, Paint.Align.LEFT)

            var pageNo = 1
            var page = document.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
            var canvas: Canvas = page.canvas
            canvas.drawColor(Color.WHITE)
            var y = M + 18f

            fun newPage() {
                document.finishPage(page)
                pageNo += 1
                page = document.startPage(PdfDocument.PageInfo.Builder(W, H, pageNo).create())
                canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                y = M + 18f
            }

            for (line in lines) {
                val p = paints[line.style] ?: paints.getValue(ExpensesExport.Style.BODY)
                val step = p.textSize + 8f
                if (y + step > H - M) newPage()
                canvas.drawText(line.text, W - M, y, p)
                line.amount?.let { canvas.drawText(it, M, y, amountPaint) }
                y += step
                if (line.style == ExpensesExport.Style.SECTION) y += 2f
            }

            document.finishPage(page)
            val out = ByteArrayOutputStream()
            document.writeTo(out)
            return out.toByteArray()
        } catch (e: Exception) {
            return null
        } finally {
            document.close()
        }
    }
}
