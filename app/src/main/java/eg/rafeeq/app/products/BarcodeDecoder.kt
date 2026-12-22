package eg.rafeeq.app.products

import com.google.zxing.BarcodeFormat
import com.google.zxing.BinaryBitmap
import com.google.zxing.DecodeHintType
import com.google.zxing.MultiFormatReader
import com.google.zxing.PlanarYUVLuminanceSource
import com.google.zxing.common.HybridBinarizer

/**
 * فك ترميز الفريم كدالة نقية (مراجعة ٢١ ديسمبر): الحاجة لـ`ImageProxy` خلّت المسار كله مش قابل
 * للاختبار من غير جهاز. الكاميرا بتقرأ البايتات وبتبعت العرض/الارتفاع/rowStride/الدوران، وده بيعمل
 * الباقي: يفكّ الحشو، يلفّ الفريم، ويقرأ.
 *
 * سبب وجوده (العطل P0): `QR_CODE` ما كانش في `POSSIBLE_FORMATS`، فالتطبيق بيرسم QR لكارت الطوارئ
 * وعمره ما قراه. والفريم كان بيتقرأ من غير `rowStride` ومن غير `rotationDegrees`، فالصورة تطلع
 * مقلوبة أو مزحلقة على أي تليفون طويل.
 */
internal object BarcodeDecoder {

    /**
     * عدد التخصيصات (قارئ/بافر). بيتقاس في تست: ٣ فريمات = تخصيص واحد. القارئ مش بيحتفظ بحالة
     * بين الفريمات، فالواحد ده كفاية — وكان بيتبني واحد جديد ٣٠ مرة في الثانية.
     */
    @Volatile
    internal var allocations: Int = 0
        private set

    private var reader: MultiFormatReader? = null

    private fun reader(): MultiFormatReader {
        reader?.let { return it }
        allocations++
        return MultiFormatReader().apply {
            setHints(
                mapOf(
                    DecodeHintType.POSSIBLE_FORMATS to listOf(
                        // A QR first: the payload is what the person pointed the camera at.
                        BarcodeFormat.QR_CODE,
                        BarcodeFormat.EAN_13,
                        BarcodeFormat.UPC_A,
                        BarcodeFormat.EAN_8,
                        BarcodeFormat.ITF,
                        BarcodeFormat.CODE_128,
                    ),
                    DecodeHintType.TRY_HARDER to true,
                ),
            )
        }.also { reader = it }
    }

    /**
     * @param bytes خام مستوى Y كما جاء من الكاميرا (بيبدأ من أول صف).
     * @param rowStride طول الصف في الذاكرة، وبيبقى أكبر من العرض على أجهزة كتير (حشو).
     * @param rotationDegrees دوران الفريم من `ImageInfo` — صفر معناه «جرّب الأربع اتجاهات».
     */
    @Synchronized // A previous camera session may still be draining its last frame.
    fun decodeLuma(
        bytes: ByteArray,
        width: Int,
        height: Int,
        rowStride: Int,
        rotationDegrees: Int,
        pixelStride: Int = 1,
    ): String? {
        if (width <= 0 || height <= 0 || pixelStride <= 0) return null
        val packed = pack(bytes, width, height, rowStride, pixelStride) ?: return null
        val attempts = if (rotationDegrees == 0) listOf(0, 90, 180, 270) else listOf(rotationDegrees)
        for (degrees in attempts) {
            val (frame, w, h) = rotate(packed, width, height, degrees)
            val text = runCatching {
                val source = PlanarYUVLuminanceSource(frame, w, h, 0, 0, w, h, false)
                reader().decodeWithState(BinaryBitmap(HybridBinarizer(source))).text
            }.getOrNull() ?: continue
            val trimmed = text.trim()
            if (trimmed.isNotEmpty()) return trimmed
        }
        return null
    }

    /** The Y plane as a packed luminance array, honouring rowStride (some devices pad each row). */
    private fun pack(bytes: ByteArray, width: Int, height: Int, rowStride: Int, pixelStride: Int): ByteArray? {
        val stride = if (rowStride <= 0) width else rowStride
        val rowBytes = (width - 1L) * pixelStride + 1L
        val needed = (height - 1L) * stride + rowBytes
        val pixels = width.toLong() * height
        if (stride < rowBytes || needed > bytes.size || pixels > Int.MAX_VALUE) return null
        if (stride == width && pixelStride == 1) {
            return if (bytes.size == pixels.toInt()) bytes else bytes.copyOfRange(0, pixels.toInt())
        }
        val out = ByteArray(pixels.toInt())
        for (y in 0 until height) {
            val base = y * stride
            for (x in 0 until width) {
                val at = base + x * pixelStride
                if (at < bytes.size) out[y * width + x] = bytes[at]
            }
        }
        return out
    }

    /** Rotate a packed luminance frame clockwise by 0/90/180/270 degrees. */
    private fun rotate(bytes: ByteArray, w: Int, h: Int, degrees: Int): Triple<ByteArray, Int, Int> =
        when (degrees % 360) {
            90 -> {
                val out = ByteArray(w * h)
                for (y in 0 until h) for (x in 0 until w) out[(h - 1 - y) + x * h] = bytes[x + y * w]
                Triple(out, h, w)
            }
            180 -> {
                val out = ByteArray(w * h)
                for (y in 0 until h) for (x in 0 until w) out[(w - 1 - x) + (h - 1 - y) * w] = bytes[x + y * w]
                Triple(out, w, h)
            }
            270 -> {
                val out = ByteArray(w * h)
                for (y in 0 until h) for (x in 0 until w) out[y + (w - 1 - x) * h] = bytes[x + y * w]
                Triple(out, h, w)
            }
            else -> Triple(bytes, w, h)
        }
}
