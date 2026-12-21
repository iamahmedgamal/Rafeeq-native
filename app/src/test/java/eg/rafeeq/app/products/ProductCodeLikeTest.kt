package eg.rafeeq.app.products

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * A code is a code and a name is a name (review, 21 Dec).
 *
 * The older rule called anything that mixed letters and digits with no space a code, so three real Arabic names
 * whose size was written without a space («داجستيف250غ», «كوكيز18قطعه», «لمبادا٢») and one Latin name with a single
 * digit («HYALO4») were hidden behind «منتج بدون اسم» while the name sat in the data.
 */
class ProductCodeLikeTest {

    @Test fun anArabicNameWithAGluedSizeIsAName() {
        assertFalse(ProductLogic.isCodeLike("داجستيف250غ"))
        assertFalse(ProductLogic.isCodeLike("كوكيز18قطعه"))
        assertFalse(ProductLogic.isCodeLike("لمبادا٢"))
    }

    @Test fun aLatinNameWithOneDigitIsAName() {
        assertFalse(ProductLogic.isCodeLike("HYALO4"))
        assertFalse(ProductLogic.isCodeLike("V8"))
        assertFalse(ProductLogic.isCodeLike("7up"))
        assertFalse(ProductLogic.isCodeLike("u5"))
        assertFalse(ProductLogic.isCodeLike("B12"))
        // A lowercase letter means a person wrote it: a size, not a supplier number.
        assertFalse(ProductLogic.isCodeLike("750ml"))
    }

    @Test fun aSupplierItemNumberIsACode() {
        assertTrue(ProductLogic.isCodeLike("3316993OH"))
        assertTrue(ProductLogic.isCodeLike("6221007038290"))
        assertTrue(ProductLogic.isCodeLike("6221033000711"))
        assertTrue(ProductLogic.isCodeLike("6222002300023"))
    }

    @Test fun anEmailIsACode() {
        assertTrue(ProductLogic.isCodeLike("stock@supplier.example"))
    }

    @Test fun twoWordsAreNeverACode() {
        assertFalse(ProductLogic.isCodeLike("Bonjorno 14"))
    }

    @Test fun anEmptyValueIsNeither() {
        assertFalse(ProductLogic.isCodeLike(""))
        assertFalse(ProductLogic.isCodeLike(null))
    }
}
