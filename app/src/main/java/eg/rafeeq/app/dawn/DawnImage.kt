package eg.rafeeq.app.dawn

/**
 * One camera frame as plain ARGB pixels. No Android types, so every step of the
 * dawn check runs on the JVM in tests — the frame is the only thing that comes
 * from the camera, and everything after it is arithmetic we can prove.
 *
 * The caller may hand over a downscaled frame: [maxSide] is the working size
 * (192 px is what the matcher was calibrated at; bigger buys nothing but time).
 */
class DawnImage(val width: Int, val height: Int, val argb: IntArray) {
    init {
        require(width > 0 && height > 0) { "empty frame" }
        require(argb.size == width * height) { "argb=${argb.size} for ${width}x$height" }
    }

    fun lumaAt(x: Int, y: Int): Float {
        val p = argb[y * width + x]
        val r = (p shr 16) and 0xFF
        val g = (p shr 8) and 0xFF
        val b = p and 0xFF
        return (0.299f * r + 0.587f * g + 0.114f * b) / 255f
    }

    companion object {
        /** Nearest-neighbour downscale that keeps the aspect ratio, longest side = [maxSide]. */
        fun resized(src: DawnImage, maxSide: Int): DawnImage {
            val longest = maxOf(src.width, src.height)
            if (longest <= maxSide) return src
            val scale = maxSide.toFloat() / longest
            val w = maxOf(1, (src.width * scale).toInt())
            val h = maxOf(1, (src.height * scale).toInt())
            val out = IntArray(w * h)
            for (y in 0 until h) {
                val sy = (y * src.height / h).coerceIn(0, src.height - 1)
                for (x in 0 until w) {
                    val sx = (x * src.width / w).coerceIn(0, src.width - 1)
                    out[y * w + x] = src.argb[sy * src.width + sx]
                }
            }
            return DawnImage(w, h, out)
        }

        fun solid(w: Int, h: Int, color: Int): DawnImage = DawnImage(w, h, IntArray(w * h) { color })

        fun rgb(r: Int, g: Int, b: Int): Int =
            (0xFF shl 24) or ((r and 0xFF) shl 16) or ((g and 0xFF) shl 8) or (b and 0xFF)
    }
}

/**
 * How much the frame can be trusted at all. A dark or flat frame cannot prove
 * anything, and the alarm must never read "unclear" as "not the place".
 */
data class DawnQuality(
    /** Mean luma, 0..1. */
    val brightness: Float,
    /** Standard deviation of luma, 0..1 — a flat wall has almost none. */
    val contrast: Float,
    /** Mean absolute Sobel response, 0..1 — blur and darkness both push it down. */
    val sharpness: Float,
) {
    /** True when the frame carries enough signal to compare at all. */
    val usable: Boolean
        get() = brightness in DawnThresholds.MIN_BRIGHTNESS..DawnThresholds.MAX_BRIGHTNESS &&
            contrast >= DawnThresholds.MIN_CONTRAST &&
            sharpness >= DawnThresholds.MIN_SHARPNESS
}

object DawnQualityMeter {
    fun measure(image: DawnImage): DawnQuality {
        val w = image.width
        val h = image.height
        var sum = 0f
        for (y in 0 until h) for (x in 0 until w) sum += image.lumaAt(x, y)
        val mean = sum / (w * h)
        var varSum = 0f
        for (y in 0 until h) for (x in 0 until w) {
            val d = image.lumaAt(x, y) - mean
            varSum += d * d
        }
        val sd = kotlin.math.sqrt(varSum / (w * h))
        var edge = 0f
        var n = 0
        for (y in 1 until h - 1) for (x in 1 until w - 1) {
            val gx = image.lumaAt(x + 1, y) - image.lumaAt(x - 1, y)
            val gy = image.lumaAt(x, y + 1) - image.lumaAt(x, y - 1)
            edge += kotlin.math.abs(gx) + kotlin.math.abs(gy)
            n++
        }
        return DawnQuality(mean, sd, if (n == 0) 0f else edge / n)
    }
}
