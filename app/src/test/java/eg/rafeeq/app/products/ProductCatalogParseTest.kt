package eg.rafeeq.app.products

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The catalogue file exists in two shapes with identical rows: the
 * data-pack envelope (`items`) and the seed file generated for assets
 * (`EGYPT_PRODUCTS_SEED`, services.json style). The parser must accept
 * both, or the directory renders empty with whichever file lands.
 */
class ProductCatalogParseTest {

    private val row = """
        {"id":"p1","name":"كوكاكولا 330 مل","nameEn":"Coca-Cola 330ml Can",
         "gtin":"05449000000996","brand":"Coca-Cola",
         "classification":"listed","verdict":"yes","category":"drinks",
         "aliases":["كولا"],"alternatives":[{"name":"V7"}]}
    """.trimIndent()

    @Test fun parsesPackShape() {
        val products = ProductCatalog.parse(
            """{"pack":"products-egypt","version":1,"count":1,"items":[$row]}"""
        )
        assertEquals(1, products.size)
        assertEquals("كوكاكولا 330 مل", products[0].name)
        assertEquals("listed", products[0].classification)
        assertEquals(listOf("كولا"), products[0].aliases)
        assertEquals("V7", products[0].alternatives[0].name)
    }

    @Test fun parsesSeedShape() {
        val products = ProductCatalog.parse("""{"EGYPT_PRODUCTS_SEED":[$row]}""")
        assertEquals(1, products.size)
        assertEquals("كوكاكولا 330 مل", products[0].name)
        assertEquals("05449000000996", products[0].gtin)
        assertEquals("drinks", products[0].category)
    }

    @Test fun bothShapesGiveIdenticalProducts() {
        val pack = ProductCatalog.parse("""{"items":[$row]}""")
        val seed = ProductCatalog.parse("""{"EGYPT_PRODUCTS_SEED":[$row]}""")
        assertEquals(pack, seed)
    }

    @Test fun unknownShapeParsesEmptyNotCrash() {
        assertTrue(ProductCatalog.parse("""{"somethingElse":[]}""").isEmpty())
        assertTrue(ProductCatalog.parse("""{"EGYPT_PRODUCTS_SEED":[]}""").isEmpty())
    }
}
