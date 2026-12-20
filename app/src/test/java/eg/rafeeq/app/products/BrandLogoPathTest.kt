package eg.rafeeq.app.products

import org.junit.Assert.assertEquals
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
}
