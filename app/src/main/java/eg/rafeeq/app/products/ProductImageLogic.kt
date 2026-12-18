package eg.rafeeq.app.products

/**
 * Pure image-choice logic for a product row — unit-tested without Android.
 *
 * Priority (the fix this file exists for): the product's own photo first,
 * the brand mark only as a fallback. The composable used to try the brand
 * mark first (`mark ?: bundledPhoto ?: remote`), so every product of a
 * known brand showed the same logo and the product photo in the record
 * never appeared.
 */
object ProductImageLogic {

    /**
     * The bundled copy of a product photo, when the record's image is one of
     * the site-hosted `product-logos/` files shipped in assets. The file
     * name is whitelisted so a crafted URL can never walk out of the asset
     * folder.
     */
    fun bundledPhotoPath(remote: String?): String? =
        remote?.takeIf { it.startsWith(ProductLogic.IMAGE_HOST + "/product-logos/") }
            ?.substringAfterLast('/')
            ?.takeIf { it.matches(Regex("[a-zA-Z0-9_-]+[.]webp")) }
            ?.let { "product-logos/$it" }

    /**
     * Load order for one product: bundled product photo, then the record's
     * remote image, then the bundled brand mark. A candidate that fails to
     * load falls through to the next, so a missing photo still ends at the
     * mark, and a missing mark still ends at the placeholder letter.
     */
    fun candidates(remote: String?, brandMark: String?): List<String> = listOfNotNull(
        bundledPhotoPath(remote),
        remote?.takeIf { it.isNotBlank() },
        brandMark?.takeIf { it.isNotBlank() },
    ).distinct()

    /**
     * True when the artwork is light (white/pale) on transparency, so it
     * would vanish on the tile's white background and needs the dark tile
     * instead. Several bundled marks are exactly that (a white wordmark
     * with no background of its own).
     *
     * [pixels] are sampled ARGB ints. A fully opaque image carries its own
     * background and never needs the dark tile, however light it is; a
     * mostly-dark mark on transparency reads fine on white and stays.
     */
    fun needsDarkBackground(pixels: IntArray): Boolean {
        if (pixels.isEmpty()) return false
        var transparent = 0
        var opaque = 0
        var light = 0
        for (pixel in pixels) {
            val alpha = pixel ushr 24
            if (alpha < 128) {
                transparent++
            } else {
                opaque++
                val r = (pixel shr 16) and 0xFF
                val g = (pixel shr 8) and 0xFF
                val b = pixel and 0xFF
                // Rec. 601 luma, 0..255; >= 204 is the pale/white artwork.
                if (299 * r + 587 * g + 114 * b >= 204_000) light++
            }
        }
        if (opaque == 0) return false
        // At least a tenth of the tile shows the background through the
        // artwork, and most of what is drawn is light.
        return transparent * 10 >= pixels.size && light * 5 >= opaque * 3
    }
}
