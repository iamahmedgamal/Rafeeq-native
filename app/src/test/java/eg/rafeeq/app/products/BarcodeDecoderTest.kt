package eg.rafeeq.app.products

import eg.rafeeq.app.qr.QrEncoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * إثبات P0 للسكانر من غير تليفون (خطة الإثبات، ٢١ ديسمبر).
 *
 * الفريم بيتولّد هنا من `QrEncoder.encode` — نفس المُرمِّز اللي بيرسم كارت الطوارئ — فالتست بيقيس
 * المسار الحقيقي: بايتات مستوى Y → فكّ حشو → لف → قراءة.
 *
 * اللي **مش** مغطى هنا: إن الجهاز بيدي فريمات بالدوران الصح، وإن الـanalyzer بيوصل في الوقت. دول
 * محتاجين جهاز حقيقي، ومش بنقول «السكانر اتصلح» على الجهاز من غير الجهاز.
 */
class BarcodeDecoderTest {

    private val payload = "https://rafeeq.app/e/AB12-CD34"

    /** QR حقيقي مرسوم في فريم رمادي: كل موديول [modulePx] بكسل، هامش هادي ٤ موديولات، غامق 0x00 وفاتح 0xFF. */
    private fun qrFrame(modulePx: Int = 8, rowPadding: Int = 0): Triple<ByteArray, Int, Int> {
        val matrix = QrEncoder.encode(payload)
        assertNotNull("المُرمِّز ما رجّعش مصفوفة", matrix)
        val modules = matrix!!.size
        val quiet = 4
        val side = (modules + quiet * 2) * modulePx
        val stride = side + rowPadding
        val bytes = ByteArray(stride * side) { 0xFF.toByte() }
        for (row in 0 until modules) {
            for (col in 0 until modules) {
                if (!matrix.dark(row, col)) continue
                for (dy in 0 until modulePx) {
                    for (dx in 0 until modulePx) {
                        val y = (row + quiet) * modulePx + dy
                        val x = (col + quiet) * modulePx + dx
                        bytes[y * stride + x] = 0x00
                    }
                }
            }
        }
        return Triple(bytes, side, side)
    }

    @Test
    fun qrPayloadDecodesFromLuma() {
        val (bytes, w, h) = qrFrame()
        assertEquals(payload, BarcodeDecoder.decodeLuma(bytes, w, h, rowStride = w, rotationDegrees = 0))
    }

    @Test
    fun qrSurvivesRotation90() {
        val (bytes, w, h) = qrFrame()
        // نفس الفريم ملفوف ٩٠°، والكاميرا بتقول ٩٠ — المفروض يترجع لطوله ويتقرأ.
        val rotated = ByteArray(w * h)
        for (y in 0 until h) for (x in 0 until w) rotated[(h - 1 - y) + x * h] = bytes[x + y * w]
        assertEquals(payload, BarcodeDecoder.decodeLuma(rotated, h, w, rowStride = h, rotationDegrees = 90))
    }

    @Test
    fun barcodeSurvivesRowStridePadding() {
        // ٢٤ بايت حشو في آخر كل صف — أجهزة كتير بتبعت الفريم كده، والقراءة القديمة كانت بتزحلق الصورة.
        val (bytes, w, h) = qrFrame(rowPadding = 24)
        assertEquals(payload, BarcodeDecoder.decodeLuma(bytes, w, h, rowStride = w + 24, rotationDegrees = 0))
    }

    @Test
    fun decoderAllocatesOnceForManyFrames() {
        val (bytes, w, h) = qrFrame()
        repeat(3) {
            assertEquals(payload, BarcodeDecoder.decodeLuma(bytes, w, h, rowStride = w, rotationDegrees = 0))
        }
        assertEquals("قارئ واحد لكل الفريمات، مش قارئ لكل فريم", 1, BarcodeDecoder.allocations)
    }
    @Test
    fun pixelStrideFrameEndsAtLastPixelWithoutTrailingPadding() {
        val (packed, w, h) = qrFrame()
        val stride = w * 2 + 8
        val bytes = ByteArray((h - 1) * stride + (w - 1) * 2 + 1)
        for (y in 0 until h) for (x in 0 until w) bytes[y * stride + x * 2] = packed[y * w + x]
        assertEquals(payload, BarcodeDecoder.decodeLuma(bytes, w, h, stride, 0, pixelStride = 2))
        assertNull(BarcodeDecoder.decodeLuma(bytes.copyOf(bytes.size - 1), w, h, stride, 0, pixelStride = 2))
    }
}
