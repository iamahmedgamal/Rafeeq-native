package eg.rafeeq.app.products

import java.io.File
import org.junit.Assert.*
import org.junit.Test

class ProductReviewIntentTest {
    @Test fun threeHumanReviewChoicesAndLegacyCompatibility() {
        assertEquals(listOf("مراجعة المقاطعة", "اقتراح بديل", "مش متأكد"), ProductReviewIntent.labels.values.toList())
        assertNull(ProductReviewIntent.problem(null, ""))
        assertNull(ProductReviewIntent.problem("boycott_review", ""))
        assertNull(ProductReviewIntent.problem("unsure", ""))
        assertNotNull(ProductReviewIntent.problem("listed", ""))
        assertNotNull(ProductReviewIntent.problem(null, "غير محدد"))
    }
    @Test fun alternativeNeedsWhatItReplacesAndStoresReviewNotVerdict() {
        assertNotNull(ProductReviewIntent.problem("alternative", " "))
        assertNotNull(ProductReviewIntent.problem("alternative", "x"))
        assertNotNull(ProductReviewIntent.problem("alternative", "x".repeat(121)))
        assertNull(ProductReviewIntent.problem("alternative", "منتج أ"))
        val note = ProductReviewIntent.note("alternative", "منتج أ")
        assertTrue(note.contains("طلب المستخدم للمراجعة: اقتراح بديل"))
        assertTrue(note.contains("بديل عن: منتج أ"))
        assertEquals("طلب المستخدم للمراجعة: مراجعة المقاطعة", ProductReviewIntent.note("boycott_review", ""))
    }
    @Test fun existingRadarAndSharedIntakeCarryReviewIntent() {
        val base = listOf(File("src/main/java"), File("app/src/main/java")).first { it.isDirectory }
        fun src(name: String) = File(base, "eg/rafeeq/app/$name").readText()
        assertTrue(src("products/ui/ProductsScreen.kt").contains("reviewIntent = reviewIntent, alternativeTo = alternativeTo"))
        val request = src("products/ProductSuggest.kt")
        assertTrue(request.contains("put(\"reviewIntent\", it)"))
        assertTrue(request.contains("put(\"alternativeTo\", draft.alternativeTo.trim())"))
        assertFalse(request.contains("put(\"classification\""))
        assertTrue(src("suggestions/ui/SuggestionSheet.kt").contains("ProductReviewIntent.note(productIntent, alternativeTo)"))
    }
}
