package eg.rafeeq.app.products

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * A record with no name must not draw a blank line (Ahmed, 21 Dec). The fallback lives in one function so every
 * screen says it the same way, and no barcode or supplier code is ever used as a name (Ahmed, 6 Dec).
 */
class ProductTitleTest {
    private fun product(
        name: String,
        brand: String? = "بونجورنو",
        nameEn: String? = "Bonjorno",
    ): Product = Product(
        id = "06221007038290", name = name, nameEn = nameEn, gtin = "06221007038290",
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

    @Test fun theBrandKeepsItsOwnCapitalisation() {
        // «Abu auf» in the name, «Abu Auf» in the brand: the row printed both spellings on one row.
        assertEquals("Abu Auf", ProductLogic.productTitle(product("Abu auf", brand = "Abu Auf")))
    }

    @Test fun publishedSkuNameWinsOverBrandOnlyName() {
        val row = product("Acme", brand = "Acme", nameEn = "Hazelnut Special Protein Bar")
        assertEquals("Hazelnut Special Protein Bar", ProductLogic.productTitle(row))
        assertEquals("Acme", ProductLogic.guideSubtitle(row))
        assertEquals("Acme", ProductLogic.productTitle(row.copy(identity = "brand")))
        assertEquals("Acme", ProductLogic.productTitle(row.copy(aliases = listOf("Hazelnut Special Protein Bar"))))
    }

    @Test fun aBarcodeInTheNameFieldIsNeverTheTitle() {
        // The four pack rows with no published name carry their own barcode in `name`.
        for (code in listOf("6223001062769", "6223950644269", "6224000738402", "6225000128309")) {
            assertEquals("منتج بدون اسم", ProductLogic.productTitle(product(code, brand = "")))
        }
    }

    @Test fun aBarcodeInTheBrandFieldIsNotABrand() {
        // 6225000128309 stores its own barcode as the brand as well.
        assertEquals("منتج بدون اسم", ProductLogic.productTitle(product("6225000128309", brand = "6225000128309")))
    }

    @Test fun aSupplierItemNumberIsNotAName() {
        // 6221007038290 carried «3316993OH» — a supplier's item number — in both the name and the English name
        // field, and it was printed as the product (review, 21 Dec).
        assertEquals("منتج بدون اسم — بونجورنو", ProductLogic.productTitle(product("3316993OH")))
        assertEquals(true, ProductLogic.isCodeLike("3316993OH"))
    }

    @Test fun shortBrandMarksThatCarryADigitAreStillNames() {
        // A digit inside a short mark is part of the brand, not evidence of a code.
        for (name in listOf("V8", "7up", "u5", "V7")) {
            assertEquals(name, ProductLogic.productTitle(product(name)))
            assertEquals(false, ProductLogic.isCodeLike(name))
        }
    }

    @Test fun theLatinLineNeverPrintsACode() {
        val arabic = "بونجورنو كابتشينو بندق 14 جم"
        assertEquals(null, ProductLogic.latinName(product(arabic, nameEn = "3316993OH")))
        assertEquals(null, ProductLogic.latinName(product(arabic, nameEn = "6221007038290")))
        assertEquals(null, ProductLogic.latinName(product(arabic, nameEn = null)))
        assertEquals(null, ProductLogic.latinName(product(arabic, nameEn = "   ")))
    }

    @Test fun theLatinLineIsThePublishedEnglishName() {
        assertEquals(
            "Bonjorno Café Cappuccino Hazelnut 14g",
            ProductLogic.latinName(product("بونجورنو كابتشينو بندق 14 جم", nameEn = "Bonjorno Café Cappuccino Hazelnut 14g")),
        )
    }

    @Test fun theLatinLineNeverRepeatsTheArabicLine() {
        assertEquals(null, ProductLogic.latinName(product("سودانية", nameEn = "سودانية")))
    }

    @Test fun arabicIndicDigitsInTheNameStillComeOutLatin() {
        assertEquals("كوكاكولا ٣٣٠".let { "كوكاكولا 330" }, ProductLogic.productTitle(product("كوكاكولا ٣٣٠")))
    }
}
