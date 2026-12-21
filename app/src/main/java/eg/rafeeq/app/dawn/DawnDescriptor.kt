package eg.rafeeq.app.dawn

/**
 * The fingerprint of one place, built from three cheap views of the same frame:
 *
 *  - a 4x4 grid of HSV histograms (8 hue x 3 saturation bins per cell), each
 *    cell normalised to sum 1 — so the fingerprint survives a change of light
 *    and of exposure, and still knows the left of the scene from the right;
 *  - edge density per cell — tiles, grout lines and a faucet have edges, a bare
 *    wall does not, and it is the part that separates "the same bathroom" from
 *    "another bathroom with the same colours";
 *  - a 64-bit dHash — the coarse layout, which survives blur and noise.
 *
 * Everything is Float/Long arithmetic: no OpenCV, no NDK, no new dependency.
 * [version] travels with the stored descriptor so a change of recipe invalidates
 * old registrations instead of silently scoring them against a new one.
 */
class DawnDescriptor(
    val cells: Int,
    val hueBins: Int,
    val satBins: Int,
    val histograms: FloatArray,
    val edgeDensity: FloatArray,
    val dHash: Long,
    /** 8x8 block means of luma, zero-mean and unit-norm: the scene's layout, shift-tolerant when compared. */
    val gridLuma: FloatArray,
    val version: Int = VERSION,
) {
    init {
        require(cells > 0 && cells * cells * hueBins * satBins == histograms.size) {
            "histogram size ${histograms.size} for ${cells}x${cells} x $hueBins x $satBins"
        }
        require(edgeDensity.size == cells * cells) { "edge density ${edgeDensity.size} for ${cells * cells} cells" }
        require(gridLuma.size == GRID * GRID) { "grid ${gridLuma.size} for ${GRID * GRID}" }
    }

    companion object {
        /** Bump when the recipe changes: old registrations must be re-taken. */
        const val VERSION = 1
        const val CELLS = 4
        const val HUE_BINS = 8
        const val SAT_BINS = 3
        /** Layout grid side: 8x8 block means, compared with a +/-1 cell shift allowance. */
        const val GRID = 8
        /** Working size every descriptor is measured at. */
        const val WORK_SIDE = 192
    }
}

object DawnDescriptors {

    /**
     * One frame → one descriptor. The frame is resized to [DawnDescriptor.WORK_SIDE]
     * first, so the same place photographed at two distances still lands on the
     * same grid.
     */
    fun describe(frame: DawnImage): DawnDescriptor {
        // One smoothing pass before anything is measured: the camera's own noise and
        // a slightly out-of-focus frame then cost the descriptor far less, and both
        // sides of a comparison are smoothed the same way, so nothing is invented.
        val img = smooth(DawnImage.resized(frame, DawnDescriptor.WORK_SIDE))
        val cells = DawnDescriptor.CELLS
        val hBins = DawnDescriptor.HUE_BINS
        val sBins = DawnDescriptor.SAT_BINS
        val hist = FloatArray(cells * cells * hBins * sBins)
        val counts = IntArray(cells * cells * hBins * sBins)

        val cw = img.width.toFloat() / cells
        val ch = img.height.toFloat() / cells
        for (y in 0 until img.height) {
            val cy = minOf((y / ch).toInt(), cells - 1)
            for (x in 0 until img.width) {
                val cx = minOf((x / cw).toInt(), cells - 1)
                val p = img.argb[y * img.width + x]
                val hsv = rgbToHsv((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF)
                val hb = minOf((hsv[0] / 360f * hBins).toInt(), hBins - 1)
                val sb = when {
                    hsv[1] < 0.18f -> 0
                    hsv[1] < 0.45f -> 1
                    else -> 2
                }
                val idx = ((cy * cells + cx) * hBins + hb) * sBins + sb
                counts[idx]++
            }
        }
        for (cell in 0 until cells * cells) {
            var total = 0
            for (k in 0 until hBins * sBins) total += counts[cell * hBins * sBins + k]
            if (total == 0) continue
            for (k in 0 until hBins * sBins) {
                hist[cell * hBins * sBins + k] = counts[cell * hBins * sBins + k].toFloat() / total
            }
        }

        val edges = FloatArray(cells * cells)
        val edgeCounts = IntArray(cells * cells)
        for (y in 1 until img.height - 1) {
            val cy = minOf((y / ch).toInt(), cells - 1)
            for (x in 1 until img.width - 1) {
                val cx = minOf((x / cw).toInt(), cells - 1)
                val gx = img.lumaAt(x + 1, y) - img.lumaAt(x - 1, y)
                val gy = img.lumaAt(x, y + 1) - img.lumaAt(x, y - 1)
                if (kotlin.math.abs(gx) + kotlin.math.abs(gy) > 0.12f) {
                    edges[cy * cells + cx] += 1f
                }
                edgeCounts[cy * cells + cx]++
            }
        }
        for (i in edges.indices) {
            if (edgeCounts[i] > 0) edges[i] /= edgeCounts[i].toFloat()
        }

        return DawnDescriptor(cells, hBins, sBins, hist, edges, dHash(img), gridLuma(img))
    }

    /**
     * 64-bit difference hash: 8x8 grid of luma, each pixel compared with its
     * right neighbour. Brightness-blind, cheap, and stable under noise.
     */
    fun dHash(img: DawnImage): Long {
        val w = 9
        val h = 8
        var bits = 0L
        var bit = 0
        for (row in 0 until h) {
            val y = minOf(((row + 0.5f) / h * img.height).toInt(), img.height - 1)
            for (col in 0 until w - 1) {
                val x0 = minOf(((col + 0.5f) / w * img.width).toInt(), img.width - 1)
                val x1 = minOf(((col + 1.5f) / w * img.width).toInt(), img.width - 1)
                if (img.lumaAt(x0, y) > img.lumaAt(x1, y)) bits = bits or (1L shl bit)
                bit++
            }
        }
        return bits
    }

    /** 3x3 box blur, edges clamped. Cheap, and it is what makes blur 4 still score. */
    fun smooth(src: DawnImage): DawnImage {
        val w = src.width
        val h = src.height
        val out = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            var r = 0; var g = 0; var b = 0; var n = 0
            for (dy in -1..1) for (dx in -1..1) {
                val xx = (x + dx).coerceIn(0, w - 1)
                val yy = (y + dy).coerceIn(0, h - 1)
                val p = src.argb[yy * w + xx]
                r += (p shr 16) and 0xFF
                g += (p shr 8) and 0xFF
                b += p and 0xFF
                n++
            }
            out[y * w + x] = DawnImage.rgb(r / n, g / n, b / n)
        }
        return DawnImage(w, h, out)
    }

    /**
     * The layout: 8x8 block means of luma, each block's mean subtracted and the
     * vector normalised. A cosine comparison over a small shift window then asks
     * "is the bright part still top-right and the dark part bottom-left", which is
     * what tells one bathroom from another that happens to use the same tiles.
     */
    fun gridLuma(img: DawnImage): FloatArray {
        val g = DawnDescriptor.GRID
        val out = FloatArray(g * g)
        for (row in 0 until g) for (col in 0 until g) {
            var sum = 0f
            var n = 0
            val y0 = row * img.height / g
            val y1 = maxOf(y0 + 1, (row + 1) * img.height / g)
            val x0 = col * img.width / g
            val x1 = maxOf(x0 + 1, (col + 1) * img.width / g)
            for (y in y0 until minOf(y1, img.height)) for (x in x0 until minOf(x1, img.width)) {
                sum += img.lumaAt(x, y)
                n++
            }
            out[row * g + col] = if (n == 0) 0f else sum / n
        }
        var mean = 0f
        for (v in out) mean += v
        mean /= out.size
        var norm = 0f
        for (i in out.indices) {
            out[i] -= mean
            norm += out[i] * out[i]
        }
        norm = kotlin.math.sqrt(norm)
        if (norm > 1e-6f) for (i in out.indices) out[i] /= norm
        return out
    }

    /** HSV with hue in degrees 0..360, saturation and value 0..1. */
    fun rgbToHsv(r: Int, g: Int, b: Int): FloatArray {
        val rf = r / 255f
        val gf = g / 255f
        val bf = b / 255f
        val max = maxOf(rf, gf, bf)
        val min = minOf(rf, gf, bf)
        val d = max - min
        val h = when {
            d < 1e-6f -> 0f
            max == rf -> (60f * ((gf - bf) / d)).let { if (it < 0) it + 360f else it }
            max == gf -> 60f * ((bf - rf) / d) + 120f
            else -> 60f * ((rf - gf) / d) + 240f
        }
        val s = if (max <= 0f) 0f else d / max
        return floatArrayOf(h, s, max)
    }
}
