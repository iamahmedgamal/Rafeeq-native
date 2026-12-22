package eg.rafeeq.app.products

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BarcodeLogicTest {

    private fun product(gtin: String?, name: String = "منتج"): Product = Product(
        id = gtin, name = name, nameEn = null, gtin = gtin,
        brand = null, parent = null, origin = null, manufacture = null,
        ownership = null, classification = "listed", verdict = "yes",
        campaign = null, reason = null, campaignSource = null,
        source = null, verifiedAt = null, category = "food",
        aliases = emptyList(), alternatives = emptyList(),
    )

    @Test
    fun cleanFoldsArabicIndicDigitsAndDropsSeparators() {
        assertEquals("6221048702891", BarcodeLogic.clean("٦٢٢١٠٤٨٧٠٢٨٩١"))
        assertEquals("6221048702891", BarcodeLogic.clean("6221 0487-0289 1"))
        assertEquals("", BarcodeLogic.clean(null))
    }

    @Test
    fun mod10AcceptsCatalogueLengthsAndRejectsBadCheckDigit() {
        assertTrue(BarcodeLogic.mod10Valid("6221048702891")) // EAN-13
        assertTrue(BarcodeLogic.mod10Valid("05449000000996")) // GTIN-14
        assertTrue(BarcodeLogic.mod10Valid("96385074")) // EAN-8
        assertFalse(BarcodeLogic.mod10Valid("6221048702892"))
        assertFalse(BarcodeLogic.mod10Valid("12345"))
        assertFalse(BarcodeLogic.mod10Valid("622104870289a"))
    }

    @Test
    fun lookupFindsAcrossLengthsByCanonicalForm() {
        val catalogue = listOf(product("05449000000996"))
        val found = BarcodeLogic.lookup(catalogue, "5449000000996")
        assertTrue(found is BarcodeLogic.Lookup.Found)
        val exact = BarcodeLogic.lookup(catalogue, "05449000000996")
        assertTrue(exact is BarcodeLogic.Lookup.Found)
    }

    @Test
    fun lookupUnknownIsHonestNoVerdict() {
        val result = BarcodeLogic.lookup(
            listOf(product("05449000000996")), "6220000000006",
        )
        assertTrue(result is BarcodeLogic.Lookup.Unknown)
        assertEquals(
            "6220000000006",
            (result as BarcodeLogic.Lookup.Unknown).code,
        )
    }

    @Test
    fun lookupInvalidNeverReachesCatalogue() {
        assertTrue(
            BarcodeLogic.lookup(emptyList(), "123") is BarcodeLogic.Lookup.Invalid,
        )
        assertTrue(
            BarcodeLogic.lookup(emptyList(), "6221048702892")
                is BarcodeLogic.Lookup.Invalid,
        )
    }

    @Test
    fun gs1HintOnlyForDocumentedEgyptPrefix() {
        assertEquals(true, BarcodeLogic.gs1Hint("6221048702891")?.contains("622"))
        assertNull(BarcodeLogic.gs1Hint("05449000000996"))
    }

    @Test
    fun mergeSeedWinsAndCatalogueFillsEmptyOnly() {
        val seed = product("05449000000996").copy(brand = "SeedBrand")
        val catalog = product("5449000000996", name = "Catalog Name")
            .copy(brand = "CatalogBrand", origin = "مصر")
        val merged = ProductMerge.merge(listOf(seed), listOf(catalog))
        assertEquals(1, merged.size)
        assertEquals("SeedBrand", merged[0].brand)
        assertEquals("مصر", merged[0].origin)
        assertEquals("منتج", merged[0].name)
    }

    @Test
    fun mergeNamespacesCatalogueOnlyIds() {
        val merged = ProductMerge.merge(
            emptyList(),
            listOf(product("6221048702891").copy(id = "row-1")),
        )
        assertEquals(1, merged.size)
        assertEquals("off:row-1", merged[0].id)
    }
    @Test
    fun qrPayloadContainingValidDigitsIsNotMistakenForAProduct() {
        assertNull(BarcodeLogic.gtinOrNull("https://example.test/6221048702891"))
        assertNull(BarcodeLogic.gtinOrNull("reference: 6221048702891"))
        assertEquals("6221048702891", BarcodeLogic.gtinOrNull("٦٢٢١٠٤٨٧٠٢٨٩١"))
        assertEquals("6221048702891", BarcodeLogic.gtinOrNull("6221 0487-0289 1"))
    }
}
