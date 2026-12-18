package eg.rafeeq.app.products

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The product photo outranks the brand mark, and light artwork on
 * transparency gets the dark tile. Both were wrong on screen: every
 * product of a known brand showed the same logo, and white wordmarks
 * vanished on the white tile.
 */
class ProductImageLogicTest {

    private val mark = "marks/cocacola.webp"
    private val bundledRemote = ProductLogic.IMAGE_HOST + "/product-logos/coke-330.webp"

    @Test fun bundledProductPhotoFirstThenRemoteThenMark() {
        assertEquals(
            listOf("product-logos/coke-330.webp", bundledRemote, mark),
            ProductImageLogic.candidates(bundledRemote, mark),
        )
    }

    @Test fun remoteProductPhotoBeforeMark() {
        val remote = "https://example.com/photos/coke-330.jpg"
        assertEquals(listOf(remote, mark), ProductImageLogic.candidates(remote, mark))
    }

    @Test fun markOnlyWhenRecordHasNoPhoto() {
        assertEquals(listOf(mark), ProductImageLogic.candidates(null, mark))
        assertEquals(listOf(mark), ProductImageLogic.candidates("  ", mark))
    }

    @Test fun noPhotoNoMarkNoCandidates() {
        assertEquals(emptyList<String>(), ProductImageLogic.candidates(null, null))
    }

    @Test fun bundledPhotoPathWhitelistsFileName() {
        assertEquals(
            "product-logos/coke-330.webp",
            ProductImageLogic.bundledPhotoPath(bundledRemote),
        )
        // A crafted name must never walk out of the asset folder.
        assertNull(
            ProductImageLogic.bundledPhotoPath(
                ProductLogic.IMAGE_HOST + "/product-logos/..%2Fsecret.webp"
            )
        )
        assertNull(ProductImageLogic.bundledPhotoPath("https://example.com/product-logos/x.webp"))
        assertNull(ProductImageLogic.bundledPhotoPath(null))
    }

    private fun argb(a: Int, r: Int, g: Int, b: Int): Int =
        (a shl 24) or (r shl 16) or (g shl 8) or b

    private val transparent = argb(0, 0, 0, 0)
    private val white = argb(255, 255, 255, 255)
    private val pale = argb(255, 240, 235, 220)
    private val dark = argb(255, 18, 63, 70)

    @Test fun whiteWordmarkOnTransparencyNeedsDarkTile() {
        // Domty-shaped: most of the tile transparent, the rest pure white.
        val pixels = IntArray(100) { if (it < 60) transparent else white }
        assertTrue(ProductImageLogic.needsDarkBackground(pixels))
    }

    @Test fun paleArtworkOnTransparencyNeedsDarkTile() {
        val pixels = IntArray(100) { if (it < 50) transparent else pale }
        assertTrue(ProductImageLogic.needsDarkBackground(pixels))
    }

    @Test fun darkMarkOnTransparencyStaysOnWhite() {
        val pixels = IntArray(100) { if (it < 60) transparent else dark }
        assertFalse(ProductImageLogic.needsDarkBackground(pixels))
    }

    @Test fun opaqueImageCarriesItsOwnBackground() {
        // Fully opaque, however light: the tile behind it never shows.
        assertFalse(ProductImageLogic.needsDarkBackground(IntArray(100) { white }))
    }

    @Test fun mixedArtworkStaysOnWhite() {
        // Half light, half dark drawn pixels: white tile still reads.
        val pixels = IntArray(100) { index ->
            when {
                index < 40 -> transparent
                index < 70 -> white
                else -> dark
            }
        }
        assertFalse(ProductImageLogic.needsDarkBackground(pixels))
    }

    @Test fun emptyOrFullyTransparentNeedsNothing() {
        assertFalse(ProductImageLogic.needsDarkBackground(IntArray(0)))
        assertFalse(ProductImageLogic.needsDarkBackground(IntArray(100) { transparent }))
    }
}
