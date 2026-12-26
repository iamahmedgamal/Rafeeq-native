package eg.rafeeq.app.share

import eg.rafeeq.app.qr.QrEncoder

/** Same canonical landing URL as the image caption; fixed public content only, never a personal invite code. */
object ShareCardQr {
    const val QUIET_MODULES = 4

    data class Pixels(val size: Int, val argb: IntArray)

    /** Integer pixels per module, opaque white quiet zone on every side. No remote QR service. */
    fun pixels(modulePixels: Int = 5): Pixels? {
        require(modulePixels in 3..12)
        val matrix = QrEncoder.encode(ShareCards.DOWNLOAD_URL) ?: return null
        val size = (matrix.size + QUIET_MODULES * 2) * modulePixels
        val out = IntArray(size * size) { -1 }
        for (r in 0 until matrix.size) for (c in 0 until matrix.size) {
            if (!matrix.dark(r, c)) continue
            val y = (r + QUIET_MODULES) * modulePixels
            val x = (c + QUIET_MODULES) * modulePixels
            for (dy in 0 until modulePixels) for (dx in 0 until modulePixels) {
                out[(y + dy) * size + x + dx] = 0xFF000000.toInt()
            }
        }
        return Pixels(size, out)
    }
}
