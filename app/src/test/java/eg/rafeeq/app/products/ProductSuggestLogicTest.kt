package eg.rafeeq.app.products

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class ProductSuggestLogicTest {

    @Test fun validWithSource() {
        assertNull(ProductSuggestLogic.problem(
            ProductSuggestLogic.Draft("منتج", "https://example.com/p", "")))
    }

    @Test fun validWithBarcodeOnly() {
        assertNull(ProductSuggestLogic.problem(
            ProductSuggestLogic.Draft("جهينة لبن", "", "6223000350065")))
    }

    @Test fun needsSourceOrBarcode() {
        assertNotNull(ProductSuggestLogic.problem(
            ProductSuggestLogic.Draft("منتج", "", "")))
    }

    @Test fun rejectsHttpSourceAndBadCheckDigit() {
        assertNotNull(ProductSuggestLogic.problem(
            ProductSuggestLogic.Draft("منتج", "http://example.com/p", "")))
        assertNotNull(ProductSuggestLogic.problem(
            ProductSuggestLogic.Draft("منتج", "", "6223000350066")))
    }

    @Test fun bodyMatchesWebContract() {
        val body = ProductSuggestLogic.body(
            ProductSuggestLogic.Draft(" منتج ", "https://example.com/p", "6223000350065"))
        assertEquals("product_suggest", body.getString("action"))
        val value = body.getJSONObject("value")
        assertEquals("منتج", value.getString("name"))
        assertEquals("6223000350065", value.getString("gtin"))
        assertEquals("", value.getString("productId"))
    }
}
