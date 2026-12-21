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

    @Test fun theBrandMarkIsTheOnlyImageDrawn() {
        // Muse (21 Dec, answer 4): «لوجو رسمي أو حرف براند فقط». A record's own photo URL is not a candidate any
        // more — the row is the brand's identity, and one record's only "image" was its own barcode.
        assertEquals(listOf(mark), ProductImageLogic.candidates(null, null, mark))
        assertEquals(listOf(mark), ProductImageLogic.candidates(null, "https://example.com/photos/coke-330.jpg", mark))
        assertEquals(
            listOf("brand-logos/abu-auf.webp"),
            ProductImageLogic.candidates(null, "brand-logos/abu-auf.webp", null),
        )
        // Nothing to draw: no mark, no logo path — the row falls to the brand letter.
        assertEquals(emptyList<String>(), ProductImageLogic.candidates("05449000000996", null, null))
        assertEquals(emptyList<String>(), ProductImageLogic.candidates(null, "  ", null))
    }

    @Test fun theBundledBrandLogoWinsOverTheRecordsOtherLogo() {
        assertEquals(
            listOf("brand-logos/abu-auf.webp", mark),
            ProductImageLogic.candidates(null, "brand-logos/abu-auf.webp", mark),
        )
    }

    @Test fun theLetterIsTheBrandsAndNeverABarcode() {
        assertEquals("أب", ProductImageLogic.brandInitials("أبو عوف", "بريتزل كاتشب أبو عوف 240-250 جم"))
        assertEquals("Bo", ProductImageLogic.brandInitials("Bonjorno", "بونجورنو كابتشينو بندق 14 جم"))
        // No usable brand: the product name's letters, if the name is a name.
        assertEquals("بر", ProductImageLogic.brandInitials(null, "بريتزل كاتشب أبو عوف 240-250 جم"))
        assertEquals("بر", ProductImageLogic.brandInitials("6225000128309", "بريتزل كاتشب أبو عوف 240-250 جم"))
        // Both are codes: a question mark, never «62».
        assertEquals("؟", ProductImageLogic.brandInitials("6225000128309", "6223001062769"))
        assertEquals("؟", ProductImageLogic.brandInitials(null, "3316993OH"))
        assertEquals("؟", ProductImageLogic.brandInitials("   ", null))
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
