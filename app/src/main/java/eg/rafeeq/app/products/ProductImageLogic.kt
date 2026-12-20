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
     * The letters a product with no photo shows: the first two letters of its name, the same rule the site's
     * BrandMark draws. The app drew one letter while the site drew two, so the same product looked like two
     * different apps (main, 20 Dec). Arabic and Latin alike take their first two letters; a name shorter than two
     * letters gives what it has, and an empty name gives the question mark.
     */
    fun initials(name: String?): String {
        val trimmed = name?.trim().orEmpty()
        if (trimmed.isEmpty()) return "؟"
        return trimmed.take(2)
    }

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
     * The bundled copy of a photo the record itself points at (`/data/product-images/<gtin>.webp`, which
     * [ProductLogic.resolveImageUrl] turns into a site URL). Resolving it back to the asset is what keeps the photo
     * working with no network — and the file name is whitelisted so a crafted path cannot walk out of the folder.
     */
    fun bundledPackPhotoPath(remote: String?): String? =
        remote?.takeIf { it.contains("/data/product-images/") }
            ?.substringAfterLast('/')
            ?.takeIf { it.matches(Regex("[0-9A-Za-z_-]+[.]webp")) }
            ?.let { "product-images/$it" }

    /**
     * The photo we ship for this barcode: `product-images/<14-digit GTIN>.webp` in assets (main, 20 Dec: the images
     * are bundled, not fetched, because a photo from the network is a photo most people do not have).
     *
     * The asset names are 14 digits with the code zero-padded, and a record's `gtin` may carry fewer — the same code
     * has to resolve to the same file either way. Anything that is not a plain digit run, or is longer than a GTIN,
     * resolves to nothing rather than to a path.
     */
    /**
     * The brand's own mark, bundled in `assets/brand-logos/` (main, 20 Dec: the site's 147 allowed brand marks are
     * shipped in the APK, so the directory shows a brand mark offline instead of a product photo or a letter). The
     * name is whitelisted the same way the other bundled paths are, so a crafted record cannot walk out of the
     * folder.
     */
    fun bundledBrandLogoPath(logo: String?): String? =
        logo?.trim()?.takeIf { it.startsWith("brand-logos/") }
            ?.removePrefix("brand-logos/")
            ?.takeIf { it.matches(Regex("[a-zA-Z0-9_.-]+[.]webp")) }
            ?.let { "brand-logos/$it" }

    /**
     * True for a path that lives inside the APK's assets, so the loader reads it with the AssetManager instead of
     * going to the network. `brand-logos/` was missing here, so a bundled mark was handed to the HTTP branch and
     * came back null (main, 21 Dec).
     */
    fun isBundledAssetPath(url: String): Boolean =
        url.startsWith("marks/") || url.startsWith("product-logos/") || url.startsWith("brand-logos/")

    fun bundledGtinPath(gtin: String?): String? {
        val digits = gtin?.trim()?.takeIf { it.isNotEmpty() && it.all { c -> c in '0'..'9' } } ?: return null
        if (digits.length > 14) return null
        return "product-images/" + digits.padStart(14, '0') + ".webp"
    }

    /**
     * Load order for one product: bundled product photo, then the record's
     * remote image, then the bundled brand mark. A candidate that fails to
     * load falls through to the next, so a missing photo still ends at the
     * mark, and a missing mark still ends at the placeholder letter.
     */
    fun candidates(gtin: String?, remote: String?, brandMark: String?): List<String> = listOfNotNull(
        // The bundled brand mark first: the owner's decision (20 Dec) is that the directory shows the company's mark,
        // not one product's photo, and a bundled mark is the one thing that also works with no network.
        bundledBrandLogoPath(remote),
        // Bundled by barcode: it works with no network, and a missing file falls through to the next source
        // instead of leaving a gap (main, 20 Dec: assets, then the site, then nothing).
        bundledPackPhotoPath(remote),
        bundledGtinPath(gtin),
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
