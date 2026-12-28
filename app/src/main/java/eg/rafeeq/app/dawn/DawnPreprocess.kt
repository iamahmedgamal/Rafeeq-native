package eg.rafeeq.app.dawn

/**
 * The geometry and the light measurement the Fajr check needs, with no Bitmap and no interpreter in sight.
 *
 * Both are here because both were decisions, not code: the two passes (center crop and letterbox) are worth 3-9
 * points on main's measurement and cost 30-60ms, and the brightness number is the gate that stops a dark frame from
 * spending one of the five attempts.
 */
object DawnPreprocess {

    /** A rectangle in source pixels: what gets scaled into the model's square. */
    data class Box(val left: Int, val top: Int, val width: Int, val height: Int)

    /** The square in the middle of the frame: the shot is taken pointing at the rug or the basin, so it is centred. */
    fun centerCrop(width: Int, height: Int): Box {
        val side = minOf(width, height).coerceAtLeast(1)
        return Box(left = (width - side) / 2, top = (height - side) / 2, width = side, height = side)
    }

    /**
     * The whole frame, scaled to fit inside a [size] square and centred on a black canvas: the second pass. Keeping
     * the full frame is what catches a rug that fills the picture edge to edge, where the crop pass cuts it.
     */
    fun letterbox(width: Int, height: Int, size: Int): Box {
        if (width <= 0 || height <= 0) return Box(0, 0, size, size)
        val scale = minOf(size.toFloat() / width, size.toFloat() / height)
        val w = (width * scale).toInt().coerceIn(1, size)
        val h = (height * scale).toInt().coerceIn(1, size)
        return Box(left = (size - w) / 2, top = (size - h) / 2, width = w, height = h)
    }

    /**
     * Mean brightness of an ARGB frame, 0..255. The spec's floor is 40: below it a frame is refused before it can
     * spend an attempt, because in the dark the washbasin reads 39% and the model cannot be asked to judge what it
     * cannot see.
     */
    fun meanBrightness(argb: IntArray): Float {
        if (argb.isEmpty()) return 0f
        var sum = 0L
        for (pixel in argb) {
            val r = (pixel shr 16) and 0xFF
            val g = (pixel shr 8) and 0xFF
            val b = pixel and 0xFF
            sum += (r + g + b) / 3
        }
        return sum.toFloat() / argb.size
    }
}
