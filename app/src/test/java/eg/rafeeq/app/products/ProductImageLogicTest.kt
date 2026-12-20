package eg.rafeeq.app.products

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
            ProductImageLogic.candidates(null, bundledRemote, mark),
        )
    }

    @Test fun remoteProductPhotoBeforeMark() {
        val remote = "https://example.com/photos/coke-330.jpg"
        assertEquals(listOf(remote, mark), ProductImageLogic.candidates(null, remote, mark))
    }

    @Test fun markOnlyWhenRecordHasNoPhoto() {
        assertEquals(listOf(mark), ProductImageLogic.candidates(null, null, mark))
        assertEquals(listOf(mark), ProductImageLogic.candidates(null, "  ", mark))
    }

    @Test fun noPhotoNoMarkNoCandidates() {
        assertEquals(emptyList<String>(), ProductImageLogic.candidates(null, null, null))
    }

    @Test fun shippedPhotoComesFromTheBarcodeFirst() {
        // The photos are bundled by barcode (main, 20 Dec): assets first, then the record's own URL, then the mark.
        val remote = "https://example.com/photos/coke-330.jpg"
        assertEquals(
            listOf("product-images/05449000000996.webp", remote, mark),
            ProductImageLogic.candidates("05449000000996", remote, mark),
        )
        // The same code with its leading zero dropped resolves to the same file: a shorter gtin is zero-padded to the
        // 14 digits the asset names use.
        assertEquals(
            "product-images/05449000000996.webp",
            ProductImageLogic.bundledGtinPath("5449000000996"),
        )
        // Nothing to resolve: not digits, or longer than a GTIN.
        assertNull(ProductImageLogic.bundledGtinPath(null))
        assertNull(ProductImageLogic.bundledGtinPath(""))
        assertNull(ProductImageLogic.bundledGtinPath("coke 330"))
        assertNull(ProductImageLogic.bundledGtinPath("123456789012345"))
    }

    @Test fun theRecordsOwnBundledPhotoBeatsTheNetwork() {
        // The catalogue's `image` is `/data/product-images/<gtin>.webp`, which resolveImageUrl turns into a site URL.
        // The asset has to come first, or the photo needs a network to appear (main, 20 Dec).
        val site = ProductLogic.IMAGE_HOST + "/data/product-images/05449000000996.webp"
        assertEquals(
            listOf("product-images/05449000000996.webp", site, mark),
            ProductImageLogic.candidates("5449000000996", site, mark),
        )
        assertEquals("product-images/05449000000996.webp", ProductImageLogic.bundledPackPhotoPath(site))
        // Only that folder, only a whitelisted file name: no walking out of assets.
        assertNull(ProductImageLogic.bundledPackPhotoPath("https://example.com/a.webp"))
        // A traversal attempt lands on a plain file name inside the folder, never above it.
        assertEquals(
            "product-images/secrets.webp",
            ProductImageLogic.bundledPackPhotoPath(
                ProductLogic.IMAGE_HOST + "/data/product-images/../../secrets.webp",
            ),
        )
    }

    @Test fun everyShippedBrandLogoIsUsedAndEveryReferenceExists() {
        // المواصفة اتغيّرت بقرار main (20 Dec): «حزّم الـ٢٢٧ وشيل الـ١٦٨» — اللوجوهات بقت هي الصورة
        // اللي بتتعرض، وصور المنتج (١٦٨) اتشالت من الشجرة. الفحص اللي كان بيحرس صور المنتج بقى بيحرس
        // اللوجوهات بنفس القاعدة: كل ملف متحزم بيشاور عليه صف، وكل صف بيشاور على ملف موجود.
        // (الملفات اليتيمة وزن محدش بيوصله، والمرجع اللي ملفه مش موجود صورة الشخص ما بيشوفهاش.)
        val roots = listOf("src/main/assets/", "app/src/main/assets/")
        val dir = roots.map { java.io.File(it + "brand-logos") }.firstOrNull { it.isDirectory }
        assertNotNull("the bundled brand-logos folder must exist", dir)
        val catalogue = roots.map { java.io.File(it + "data/products.json") }.firstOrNull { it.isFile }
        assertNotNull("the bundled products.json must exist", catalogue)
        val referenced = mutableSetOf<String>()
        val items = org.json.JSONObject(catalogue!!.readText()).getJSONArray("items")
        for (i in 0 until items.length()) {
            val logo = items.getJSONObject(i).optString("logo")
            if (logo.isBlank()) continue
            referenced += ProductImageLogic.bundledBrandLogoPath(logo) ?: ""
        }
        referenced.remove("")
        assertTrue("the catalogue must point at bundled brand logos", referenced.isNotEmpty())
        val files = dir!!.listFiles { f -> f.name.endsWith(".webp") }
            ?.map { "brand-logos/" + it.name }?.toSet().orEmpty()
        assertEquals("referenced but missing: " + (referenced - files).take(5), emptySet<String>(), referenced - files)
        assertEquals("on disk but never used: " + (files - referenced).take(5), emptySet<String>(), files - referenced)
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
