package eg.rafeeq.app.products

import org.junit.Assert.*
import org.junit.Test

class ProductDirectoryTest {
    @Test fun normalisesDigitsOnly() {
        assertEquals("6223001234567", ProductDirectory.normaliseBarcode("٦٢٢٣٠٠١٢٣٤٥٦٧"))
        assertEquals("123456", ProductDirectory.normaliseBarcode("12 34-56"))
    }

    @Test fun validatesKnownEan13ChecksumWithoutInferringOrigin() {
        assertTrue(ProductDirectory.isValidGtin("4006381333931"))
        assertFalse(ProductDirectory.isValidGtin("4006381333932"))
    }

    @Test fun rejectsUnsupportedLengthsAndLetters() {
        assertFalse(ProductDirectory.isValidGtin("12345"))
        assertFalse(ProductDirectory.isValidGtin("abcdefghijklm"))
    }

    @Test fun cleansAndBoundsUserSuggestion() {
        val item = ProductDirectory.cleanSuggestion("  عصير   مانجو ", " شركة مثال ", "4006381333931", "  ملاحظة ")
        assertNotNull(item)
        assertEquals("عصير مانجو", item!!.name)
        assertEquals("شركة مثال", item.brand)
        assertNull(ProductDirectory.cleanSuggestion("x", "", "", ""))
        assertNull(ProductDirectory.cleanSuggestion("منتج", "", "4006381333932", ""))
    }

    @Test fun encodeDecodeRoundTripAndIgnoreMalformedRows() {
        val item = ProductSuggestion("منتج", "علامة", "4006381333931", "ملاحظة", 123L)
        val decoded = ProductDirectory.decode(ProductDirectory.encode(listOf(item)))
        assertEquals(listOf(item), decoded)
        assertTrue(ProductDirectory.decode("not-json").isEmpty())
    }

    @Test fun duplicateSuggestionsAreNotAddedTwice() {
        val first = ProductSuggestion("منتج", "", "4006381333931", "", 10L)
        val duplicate = ProductSuggestion("منتج", "علامة مختلفة", "4006381333931", "", 0L)
        assertEquals(listOf(first), ProductDirectory.add(listOf(first), duplicate, 20L))
    }
}
