package eg.rafeeq.app.products

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Muse's five answers on the products directory (21 December), pinned in the screen's own source: the verdict badge
 * hides inside its own filter, the category is a heading and not a row fact, the chips are whole with no arrow over
 * the text, the row's image is the brand's mark or its letters (never a barcode), and the Arabic name is the line
 * with the Latin one under it.
 *
 * What it does NOT do: it does not prove the row looks right. The render is the human check.
 */
class ProductsDirectoryCopyTest {

    private fun mainSource(relative: String): String {
        val roots = listOf("src/main/java", "app/src/main/java")
        val root = roots.map { File(it) }.firstOrNull { it.isDirectory }
            ?: error("no main source root found from ${File("").absolutePath}")
        return File(root, relative).readText()
    }

    private val screen get() = mainSource("eg/rafeeq/app/products/ui/ProductsScreen.kt")

    private fun count(haystack: String, needle: String): Int =
        Regex(Regex.escape(needle)).findAll(haystack).count()

    @Test fun theBadgeHidesInsideItsOwnFilter() {
        val text = screen
        assertTrue(
            "the badge must be drawn only where the verdict is not the filter itself",
            text.contains("classification != ProductLogic.CLASS_LISTED && classification != ProductLogic.CLASS_REVIEWED"),
        )
        // 21 Dec part 6: the badge moved into the card's block form, so the guard is asserted
        // by count, not by one literal line: exactly one badge, and it only exists under the flag.
        assertEquals(
            "exactly one badge call in the directory",
            1,
            count(text, "ProductVerdictBadge(product)"),
        )
        assertTrue(
            "the badge must sit under showVerdict",
            Regex("if \\(showVerdict\\)\\s*\\{?\\s*ProductVerdictBadge\\(product\\)").containsMatchIn(text),
        )
    }

    @Test fun theCategoryIsAHeadingNotARowFact() {
        val text = screen
        assertEquals(
            "the category must not ride the product row",
            0,
            count(text, "ProductLogic.categoryLabel(product.category)"),
        )
        // It is still the browsing list's heading, which is the one place it belongs.
        assertTrue(text.contains("ProductsSearchAssistantChrome.tr(ProductLogic.categoryLabel(key))"))
    }

    @Test fun theChipsAreWholeAndNoArrowSitsOverTheText() {
        val text = screen
        assertEquals("the chevron overlay must be gone", 0, count(text, "lucide_chevron_right"))
        assertEquals("the fade over the chips must be gone", 0, count(text, "Brush.horizontalGradient"))
        // Lane B, 22 Dec: the category chips wrap in a FlowRow like the verdict chips, so no filter
        // sits clipped at the edge behind a fade; the scrolling row itself must stay gone.
        assertTrue("category chips must wrap, not scroll", text.contains("counts.forEach { (key, count) ->"))
        assertEquals("the scrolling chip row must be gone", 0, count(text, "ChipScrollRow"))
    }

    @Test fun theRowShowsTheBrandsMarkOrItsLettersAndNeverABarcode() {
        val image = mainSource("eg/rafeeq/app/products/ui/ProductImage.kt")
        assertTrue(
            "the placeholder must come from the brand, not the product name's digits",
            image.contains("ProductImageLogic.brandInitials(product.brand, ProductLogic.displayName(product.name))"),
        )
        val logic = mainSource("eg/rafeeq/app/products/ProductImageLogic.kt")
        val candidates = logic.substringAfter("fun candidates(").substringBefore("\n    /**")
        assertEquals("no product photo may be a candidate", 0, count(candidates, "bundledGtinPath"))
        assertEquals("no product photo may be a candidate", 0, count(candidates, "bundledPackPhotoPath"))
        assertTrue(candidates.contains("bundledBrandLogoPath(remote)"))
    }

    @Test fun theArabicNameIsTheLineAndTheLatinNameSitsUnderIt() {
        val text = screen
        // 21 Dec, screenshot review 3: the row is two lines — the Arabic name, then one muted line carrying the Latin
        // name and the brand. It used to be three, with the brand on a line of its own.
        // 21 Dec part 6: the card asks ProductLogic.guideSubtitle for the line instead of
        // assembling it inline; the rule (Latin name then brand, once each) lives in that helper.
        assertTrue(
            "the card must print the guide subtitle line",
            text.contains("ProductLogic.guideSubtitle(product)"),
        )
        assertTrue("the subtitle line is drawn when it exists", text.contains("if (subtitle != null)"))
        val catalog = mainSource("eg/rafeeq/app/products/ProductCatalog.kt")
        assertTrue(
            "the subtitle carries the Latin name and the brand",
            catalog.contains("latinName(product),") && catalog.contains("displayBrand(product)?.takeIf"),
        )
        assertTrue("the brand must not have a line of its own again", !text.contains("product.brand?.takeIf { it.isNotBlank() },\n                    product.origin"))
        val sheet = mainSource("eg/rafeeq/app/products/ui/ProductSheet.kt")
        assertTrue(sheet.contains("ProductLogic.latinName(product)?.let { MutedText(it) }"))
    }
}
