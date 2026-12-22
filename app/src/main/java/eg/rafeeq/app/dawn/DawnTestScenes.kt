package eg.rafeeq.app.dawn

import kotlin.math.cos
import kotlin.math.sin

/**
 * Synthetic scenes for the dawn check. Not a stand-in for the real calibration —
 * the numbers in DawnThresholds come from these, and the file that must grow is
 * the one with real photographs of real bathrooms. What these prove is that the
 * descriptor separates "the same place, changed" from "a different place" at all,
 * and that no arithmetic path returns MATCH for a frame it should not.
 */
class Rng(seed: Int) {
    private var s = seed.toLong() or 1L
    fun next(): Float {
        s = (s * 6364136223846793005L + 1442695040888963407L)
        val v = (s ushr 33).toInt() and 0x7FFFFFFF
        return v / 0x7FFFFFFF.toFloat()
    }
    fun range(a: Float, b: Float): Float = a + (b - a) * next()
}

object DawnTestScenes {

    fun bathroom(
        seed: Int,
        tile: Int,
        rugAt: Pair<Int, Int>,
        rugColor: Int,
        faucetAt: Pair<Int, Int>,
        mirror: Boolean,
    ): DawnImage {
        val w = 480
        val h = 640
        val px = IntArray(w * h)
        val rng = Rng(seed)
        val grout = DawnImage.rgb(120, 118, 112)
        for (y in 0 until h) for (x in 0 until w) {
            val isGrout = (x % tile == 0) || (y % tile == 0)
            px[y * w + x] = if (isGrout) grout else DawnImage.rgb(
                (205 + rng.range(-6f, 6f)).toInt().coerceIn(0, 255),
                (200 + rng.range(-6f, 6f)).toInt().coerceIn(0, 255),
                (188 + rng.range(-6f, 6f)).toInt().coerceIn(0, 255),
            )
        }
        val (rx, ry) = rugAt
        for (y in ry until minOf(ry + 150, h)) for (x in rx until minOf(rx + 210, w)) {
            val stripe = ((x - rx) / 18) % 2 == 0
            px[y * w + x] = if (stripe) rugColor else DawnImage.rgb(238, 232, 214)
        }
        val (fx, fy) = faucetAt
        for (y in fy until minOf(fy + 60, h)) for (x in fx until minOf(fx + 16, w)) {
            px[y * w + x] = DawnImage.rgb(190, 196, 202)
        }
        for (y in fy + 50 until minOf(fy + 62, h)) for (x in fx until minOf(fx + 70, w)) {
            px[y * w + x] = DawnImage.rgb(205, 210, 216)
        }
        if (mirror) {
            for (y in 40 until 200) for (x in 30 until 230) {
                val v = 150 + (y - 40) / 2
                px[y * w + x] = DawnImage.rgb(v, v + 6, v + 14)
            }
        }
        return DawnImage(w, h, px)
    }

    /** The first registered place: the sink corner. */
    fun placeA(): DawnImage = bathroom(7, 40, 60 to 380, DawnImage.rgb(120, 30, 40), 330 to 120, true)

    /** A different room with the same tiles and a rug of its own. */
    fun placeB(): DawnImage = bathroom(91, 55, 210 to 220, DawnImage.rgb(30, 70, 120), 60 to 300, false)

    /** A third room, so "reject" is not one lucky comparison. */
    fun placeC(): DawnImage = bathroom(1234, 32, 120 to 120, DawnImage.rgb(40, 90, 60), 300 to 420, true)

    fun brightness(src: DawnImage, factor: Float): DawnImage {
        val out = IntArray(src.argb.size)
        for (i in src.argb.indices) {
            val p = src.argb[i]
            out[i] = DawnImage.rgb(
                ((((p shr 16) and 0xFF) * factor).toInt()).coerceIn(0, 255),
                ((((p shr 8) and 0xFF) * factor).toInt()).coerceIn(0, 255),
                (((p and 0xFF) * factor).toInt()).coerceIn(0, 255),
            )
        }
        return DawnImage(src.width, src.height, out)
    }

    fun translate(src: DawnImage, dx: Int, dy: Int): DawnImage {
        val out = IntArray(src.argb.size)
        for (y in 0 until src.height) for (x in 0 until src.width) {
            val sx = (x - dx).coerceIn(0, src.width - 1)
            val sy = (y - dy).coerceIn(0, src.height - 1)
            out[y * src.width + x] = src.argb[sy * src.width + sx]
        }
        return DawnImage(src.width, src.height, out)
    }

    fun rotate(src: DawnImage, degrees: Float): DawnImage {
        val out = IntArray(src.argb.size)
        val rad = Math.toRadians(degrees.toDouble())
        val c = cos(rad).toFloat()
        val s = sin(rad).toFloat()
        val cx = src.width / 2f
        val cy = src.height / 2f
        for (y in 0 until src.height) for (x in 0 until src.width) {
            val dx = x - cx
            val dy = y - cy
            out[y * src.width + x] = sample(src, c * dx + s * dy + cx, -s * dx + c * dy + cy)
        }
        return DawnImage(src.width, src.height, out)
    }

    private fun sample(src: DawnImage, x: Float, y: Float): Int {
        val x0 = x.toInt().coerceIn(0, src.width - 1)
        val y0 = y.toInt().coerceIn(0, src.height - 1)
        val x1 = (x0 + 1).coerceAtMost(src.width - 1)
        val y1 = (y0 + 1).coerceAtMost(src.height - 1)
        val fx = (x - x0).coerceIn(0f, 1f)
        val fy = (y - y0).coerceIn(0f, 1f)
        fun mix(a: Int, b: Int, t: Float): Int = (a + (b - a) * t).toInt().coerceIn(0, 255)
        fun ch(shift: Int): Int {
            val p00 = (src.argb[y0 * src.width + x0] shr shift) and 0xFF
            val p10 = (src.argb[y0 * src.width + x1] shr shift) and 0xFF
            val p01 = (src.argb[y1 * src.width + x0] shr shift) and 0xFF
            val p11 = (src.argb[y1 * src.width + x1] shr shift) and 0xFF
            return mix(mix(p00, p10, fx), mix(p01, p11, fx), fy)
        }
        return DawnImage.rgb(ch(16), ch(8), ch(0))
    }

    fun blur(src: DawnImage, radius: Int): DawnImage {
        if (radius <= 0) return src
        val out = IntArray(src.argb.size)
        for (y in 0 until src.height) for (x in 0 until src.width) {
            var r = 0; var g = 0; var b = 0; var n = 0
            for (dy in -radius..radius) for (dx in -radius..radius) {
                val xx = (x + dx).coerceIn(0, src.width - 1)
                val yy = (y + dy).coerceIn(0, src.height - 1)
                val p = src.argb[yy * src.width + xx]
                r += (p shr 16) and 0xFF; g += (p shr 8) and 0xFF; b += p and 0xFF; n++
            }
            out[y * src.width + x] = DawnImage.rgb(r / n, g / n, b / n)
        }
        return DawnImage(src.width, src.height, out)
    }

    fun noise(src: DawnImage, sigma: Float, seed: Int): DawnImage {
        val rng = Rng(seed)
        val out = IntArray(src.argb.size)
        for (i in src.argb.indices) {
            val p = src.argb[i]
            fun ch(shift: Int): Int = ((((p shr shift) and 0xFF) + rng.range(-sigma, sigma)).toInt()).coerceIn(0, 255)
            out[i] = DawnImage.rgb(ch(16), ch(8), ch(0))
        }
        return DawnImage(src.width, src.height, out)
    }

    /** A flat wall: bright and clean, and it must never read as "a different place". */
    fun flatWall(w: Int = 480, h: Int = 640): DawnImage =
        DawnImage(w, h, IntArray(w * h) { DawnImage.rgb(198, 196, 190) })
}
