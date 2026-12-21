package eg.rafeeq.app.products

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A record with no name must not draw a blank line (Ahmed, 21 Dec). The fallback lives in one function so every
 * screen says it the same way, and no barcode or supplier code is ever used as a name (Ahmed, 6 Dec).
 */
class ProductTitleTest {
    private fun product(name: String, brand: String? = "بونجورنو"): Product = Product(
        id = "06221007038290", name = name, nameEn = "Bonjorno", gtin = "06221007038290",
        brand = brand, parent = null, origin = null, manufacture = null, ownership = null,
        classification = "unknown", verdict = "unknown", campaign = null, reason = null,
        campaignSource = null, source = "https://world.openfoodfacts.org/product/6221007038290",
        verifiedAt = "2026-12-15", category = "drinks", aliases = emptyList(), alternatives = emptyList(),
    )

    @Test fun aRealNameIsPrintedAsIs() {
        assertEquals("بونجورنو كابتشينو بندق 14 جم", ProductLogic.productTitle(product("بونجورنو كابتشينو بندق 14 جم")))
    }

    @Test fun anEmptyNameFallsBackToTheBrand() {
        assertEquals("منتج بدون اسم — بونجورنو", ProductLogic.productTitle(product("")))
    }

    @Test fun aWhitespaceNameCountsAsEmpty() {
        assertEquals("منتج بدون اسم — بونجورنو", ProductLogic.productTitle(product("   ")))
    }

    @Test fun noBrandLeavesThePlainFallbackWithoutATrailingDash() {
        assertEquals("منتج بدون اسم", ProductLogic.productTitle(product("", brand = null)))
        assertEquals("منتج بدون اسم", ProductLogic.productTitle(product("", brand = "  ")))
    }

    @Test fun arabicIndicDigitsInTheNameStillComeOutLatin() {
        assertEquals("كوكاكولا ٣٣٠".let { "كوكاكولا 330" }, ProductLogic.productTitle(product("كوكاكولا ٣٣٠")))
    }
}
