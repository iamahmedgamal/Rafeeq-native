package eg.rafeeq.app.products

import org.junit.Assert.*
import org.junit.Test

class ProductBrandGroupingTest {
    private val records = ProductCatalog.parse("""
        [
          {"gtin":"4006381333931","identity":"barcode","name":"أكمي Pistachios","nameEn":"Acme Pistachios","brand":"Acme","category":"أخرى","classification":"listed","verdict":"yes","source":"https://example.test/pistachios"},
          {"gtin":"12345670","identity":"barcode","name":"Acme Candy","nameEn":"Acme Candy","brand":"Acme","category":"other","classification":"reviewed","verdict":"no"},
          {"gtin":"96385074","identity":"barcode","name":"Acme Water","nameEn":"Acme Water","brand":"Acme","category":"other","classification":"unlisted"},
          {"identity":"brand","name":"Acme Coffee","nameEn":"Acme Coffee","brand":"Acme Coffee","classification":"listed","verdict":"yes","source":"https://example.test/coffee"}
        ]
    """.trimIndent())
    private val groups = ProductBrandGrouping.groups(records)
    @Test fun exactBrandOnlyAndNoGlobalVerdict() {
        val group = ProductBrandGrouping.find(groups, "acme")!!
        assertEquals(3, group.products.size)
        assertEquals(1, group.listed)
        assertEquals(1, group.reviewed)
        assertEquals(1, group.unclassified)
        assertNull(group.explicitVerdict)
        assertEquals(1, ProductBrandGrouping.find(groups, "Acme Coffee")!!.brandRecords.size)
        assertNotNull(ProductBrandGrouping.find(groups, "Acme Coffee")!!.explicitVerdict)
    }
    @Test fun bilingualBrandAliasAndSkuSearch() {
        assertEquals("acme", ProductBrandGrouping.find(groups, "أكمي")?.key)
        assertNull(ProductBrandGrouping.find(groups, "Acme Pistachios"))
        assertEquals(listOf("4006381333931"), ProductBrandGrouping.productResults(records, "Acme Pistachios", ProductLogic.CATEGORY_ALL).map { it.gtin })
    }
    @Test fun exactBarcodeDoesNotInheritBrandOrGuessAmbiguousRows() {
        assertEquals("yes", ProductBrandGrouping.productResults(records, "4006381333931", ProductLogic.CATEGORY_ALL).single().verdict)
        assertEquals("no", ProductBrandGrouping.productResults(records, "12345670", ProductLogic.CATEGORY_ALL).single().verdict)
        assertTrue(ProductBrandGrouping.productResults(records, "00000000", ProductLogic.CATEGORY_ALL).isEmpty())
        assertTrue(ProductBrandGrouping.productResults(records + records.first(), "4006381333931", ProductLogic.CATEGORY_ALL).isEmpty())
    }
    @Test fun unclassifiedCategoryPreservesAllSourceRows() {
        val group = ProductBrandGrouping.find(groups, "Acme")!!
        assertEquals(listOf("other" to 3), ProductLogic.categoryCounts(group.records))
        assertEquals(3, ProductBrandGrouping.productResults(group.records, "", "other").size)
    }
}
