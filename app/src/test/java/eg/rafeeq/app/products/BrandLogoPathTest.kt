package eg.rafeeq.app.products

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** The bundled brand mark's path: whitelisted file name, nothing else resolves (main, 20 Dec). */
class BrandLogoPathTest {

    @Test
    fun aBundledBrandLogoResolves() {
        assertEquals("brand-logos/brand-abuauf-dark.webp", ProductImageLogic.bundledBrandLogoPath("brand-logos/brand-abuauf-dark.webp"))
    }

    @Test
    fun aPathOutsideTheFolderResolvesToNothing() {
        assertNull(ProductImageLogic.bundledBrandLogoPath("product-logos/brand-abuauf-dark.webp"))
        assertNull(ProductImageLogic.bundledBrandLogoPath("../brand-logos/x.webp"))
    }

    @Test
    fun aNonWebpOrEmptyNameResolvesToNothing() {
        assertNull(ProductImageLogic.bundledBrandLogoPath("brand-logos/logo.svg"))
        assertNull(ProductImageLogic.bundledBrandLogoPath("brand-logos/"))
        assertNull(ProductImageLogic.bundledBrandLogoPath(null))
    }

    @Test
    fun theBrandLogoIsTriedBeforeTheProductPhoto() {
        val logo = "brand-logos/company-juhayna.webp"
        assertEquals(logo, ProductImageLogic.candidates("1056077400556", logo, null).first())
    }

    @Test
    fun aCatalogueRowWithABundledMarkReachesTheImageLoader() {
        // المسار الكامل: صف من products.json → ProductCatalog.resolveImageUrl → ProductImageLogic.
        // التست القديم كان بيتأكد إن الملف موجود وإن الكتالوج بيشاور عليه، مش إن الصف بيوصل للودر —
        // فالعيب (brand-logos/ بترجع null) عدّى وهو بيدوّر (main، 21 Dec).
        val roots = listOf("src/main/assets/", "app/src/main/assets/")
        val catalogue = roots.map { java.io.File(it + "data/products.json") }.firstOrNull { it.isFile }
        assertNotNull("the bundled products.json must exist", catalogue)
        val items = org.json.JSONObject(catalogue!!.readText()).getJSONArray("items")
        var checked = 0
        for (i in 0 until items.length()) {
            val row = items.getJSONObject(i)
            val logo = row.optString("logo")
            if (logo.isBlank()) continue
            val resolved = ProductLogic.resolveImageUrl(logo)
            assertEquals("a bundled mark must survive resolveImageUrl: $logo", logo, resolved)
            assertEquals(
                "the bundled mark must be the first candidate: $logo",
                logo, ProductImageLogic.candidates(row.optString("gtin").ifBlank { null }, resolved, null).first(),
            )
            checked++
            if (checked >= 25) break
        }
        assertTrue("the catalogue must carry bundled marks to check", checked > 0)
    }

    @Test
    fun aBundledMarkIsReadFromTheApkNotTheNetwork() {
        // الودر بيفرّق بين أصل جوه الـAPK ولينك. `brand-logos/` كان ناقص من الشرط، فالشعار كان بيروح
        // لفرع الـHTTP ويرجع null — يعني الملف موجود ومش بيتقري (main، 21 Dec).
        assertTrue(ProductImageLogic.isBundledAssetPath("brand-logos/company-juhayna.webp"))
        assertTrue(ProductImageLogic.isBundledAssetPath("product-logos/coke-330.webp"))
        assertTrue(ProductImageLogic.isBundledAssetPath("marks/pepsi.webp"))
        assertFalse(ProductImageLogic.isBundledAssetPath("https://rafeeq-eg.pages.dev/brand-logos/x.webp"))
    }
}
