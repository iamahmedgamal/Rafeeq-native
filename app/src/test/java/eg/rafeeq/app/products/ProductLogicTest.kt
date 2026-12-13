package eg.rafeeq.app.products

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductLogicTest {

    private fun product(
        name: String = "كوكاكولا 330 مل",
        nameEn: String? = "Coca-Cola 330ml Can",
        gtin: String? = "05449000000996",
        brand: String? = "Coca-Cola",
        classification: String = "listed",
        category: String = "drinks",
        aliases: List<String> = listOf("كوكا كولا", "كولا", "Coke"),
        alternatives: List<ProductAlternative> = listOf(
            ProductAlternative("سبيرو سباتس (Spiro Spathis)", "https://www.spirospathis.com/", null)
        ),
    ): Product = Product(
        id = gtin, name = name, nameEn = nameEn, gtin = gtin, brand = brand,
        parent = "The Coca-Cola Company", origin = "الولايات المتحدة",
        manufacture = null, ownership = null, classification = classification,
        verdict = if (classification == "listed") "yes" else "no",
        campaign = null, reason = null, campaignSource = null, source = null,
        verifiedAt = "2026-12-01", category = category, aliases = aliases,
        alternatives = alternatives,
    )

    @Test fun searchMatchesNameAliasBrandAndBarcode() {
        val coke = product()
        assertTrue(ProductLogic.matchesQuery(coke, "كوكاكولا"))
        assertTrue(ProductLogic.matchesQuery(coke, "كولا"))
        assertTrue(ProductLogic.matchesQuery(coke, "coke"))
        assertTrue(ProductLogic.matchesQuery(coke, "Coca Cola"))
        assertTrue(ProductLogic.matchesQuery(coke, "5449000000996"))
        assertTrue(ProductLogic.matchesQuery(coke, ""))
        assertFalse(ProductLogic.matchesQuery(coke, "بيبسي"))
    }

    @Test fun searchFoldsArabicVariants() {
        val spiro = product(
            name = "سبيرو سباتس (مشروب غازي مصري)", nameEn = "Spiro Spathis Soda",
            gtin = null, brand = "Spiro Spathis", classification = "reviewed",
            aliases = listOf("سبيرو سباتس"),
        )
        // Hamza/ya spelling variants fold to the same key.
        assertTrue(ProductLogic.matchesQuery(spiro, "غازى مصرى"))
        assertEquals("الاسكندريه", ProductLogic.searchKey("الإسكندرية"))
    }

    @Test fun filterCombinesClassificationCategoryAndQuery() {
        val coke = product()
        val spiro = product(
            name = "سبيرو سباتس", gtin = null, classification = "reviewed",
            aliases = listOf("سبيرو سباتس"), alternatives = emptyList(),
        )
        val soap = product(
            name = "صابون", gtin = null, category = "personal",
            aliases = emptyList(), alternatives = emptyList(),
        )
        val all = listOf(coke, spiro, soap)
        assertEquals(3, ProductLogic.filter(all, "", "all", "all").size)
        assertEquals(listOf(coke, soap), ProductLogic.filter(all, "", "listed", "all"))
        assertEquals(listOf(spiro), ProductLogic.filter(all, "", "reviewed", "drinks"))
        assertEquals(listOf(soap), ProductLogic.filter(all, "", "all", "personal"))
        assertTrue(ProductLogic.filter(all, "مش موجود", "all", "all").isEmpty())
    }

    @Test fun categoryNormalisationFoldsOnlyLabels() {
        assertEquals("snacks", ProductLogic.normaliseCategory("سناكس"))
        assertEquals("canned", ProductLogic.normaliseCategory("معلبات"))
        assertEquals("personal", ProductLogic.normaliseCategory("personal care"))
        assertEquals("drinks", ProductLogic.normaliseCategory("drinks"))
    }

    @Test fun alternativesKeepTwoDistinctLabels() {
        val layers = ProductLogic.alternativesLayers(product())
        assertEquals(2, layers.size)
        assertEquals(ProductLogic.INLINE_LABEL, layers[0].label)
        assertEquals("بدائل من نفس التصنيف", layers[1].label)
        assertTrue(layers[1].items.any { it.name == "V7" })
    }

    @Test fun categoryLayerNeverShowsForReviewedOrUncoveredCategory() {
        val reviewed = product(classification = "reviewed", alternatives = emptyList())
        assertTrue(ProductLogic.alternativesLayers(reviewed).isEmpty())
        val uncovered = product(category = "baby", alternatives = emptyList())
        assertTrue(ProductLogic.alternativesLayers(uncovered).isEmpty())
    }

    @Test fun categoryCountsFollowDisplayOrder() {
        val counts = ProductLogic.categoryCounts(
            listOf(product(), product(name = "أكل", category = "food"))
        )
        assertEquals(listOf("food" to 1, "drinks" to 1), counts)
    }
}
