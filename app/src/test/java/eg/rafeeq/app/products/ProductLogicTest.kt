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

    @Test fun aPatchThatMatchesNoRowIsReportedNotSwallowed() {
        val rows = listOf(product(gtin = "6221000000003"))
        val patches = mapOf(
            "6221000000003" to ProductLogic.VerdictPatch(verdict = "no"),
            "6221000000010" to ProductLogic.VerdictPatch(verdict = "yes"),
        )
        assertEquals(listOf("6221000000010"), ProductLogic.unmatchedGtins(rows, patches))
        assertEquals(emptyList<String>(), ProductLogic.unmatchedGtins(rows, mapOf("6221000000003" to ProductLogic.VerdictPatch())))
    }

    @Test fun theVerdictPackRefusesWhatItCannotApply() {
        // The refusal contract is the guard that keeps a wrong verdict off a screen: yes/no only, a real barcode only,
        // and every refused row comes back with its reason instead of disappearing.
        val pack = ProductCatalog.parseVerdicts(
            """
            {"items":[
              {"gtin":"6221000000003","verdict":"yes","source":"https://example.org/a","basis":"source"},
              {"gtin":"6221000000010","verdict":"no","verdictBasis":"decision","sourceStatus":"absent"},
              {"gtin":"6221000000034","verdict":"yes","source":"http://insecure.example/x"},
              {"gtin":"6221000000027","verdict":"maybe"},
              {"gtin":"12345","verdict":"yes"},
              {"verdict":"yes"}
            ]}
            """.trimIndent()
        )
        // A row with no source, and a row whose source is not https, are refused: a verdict may never land on a
        // row while its old citation stays, and the publisher applies the same condition.
        assertEquals(setOf("6221000000003"), pack.patches.keys)
        assertEquals("yes", pack.patches["6221000000003"]?.verdict)
        assertEquals("source", pack.patches["6221000000003"]?.basis)
        assertEquals(5, pack.skipped.size)
        assertTrue(pack.skipped.any { it.contains("no https source") })
        assertTrue(pack.skipped.any { it.contains("maybe") })
        assertTrue(pack.skipped.any { it.contains("12345") })
        assertTrue(pack.skipped.any { it.contains("no gtin") })
        // A bare array is accepted too, and junk is not a crash.
        assertEquals(
            1,
            ProductCatalog.parseVerdicts("""[{"gtin":"6221000000041","verdict":"no","source":"https://example.org/b"}]""")
                .patches.size,
        )
        assertTrue(ProductCatalog.parseVerdicts("not json").patches.isEmpty())
        assertTrue(ProductCatalog.parseVerdicts(null).patches.isEmpty())
    }
    @Test fun aPublishedVerdictOverridesTheRowAndLeavesEverythingElseAlone() {
        // The verdict pack is the one part of the catalogue that changes without a build (Ahmed, 21 Dec). It is
        // applied by gtin over the merged rows: the row keeps its name, brand and category, and only the fields the
        // pack actually carries move. A pack row that names nothing changes nothing.
        val rows = listOf(
            product(gtin = "6221000000003", classification = "listed"),
            product(gtin = "6221000000027", classification = "reviewed"),
            product(gtin = null, classification = "listed"),
        )
        val out = ProductLogic.applyVerdicts(
            rows,
            mapOf(
                "6221000000003" to ProductLogic.VerdictPatch(
                    verdict = "no", classification = "reviewed",
                    basis = "decision", source = "https://example.org/row", verifiedAt = "2026-12-21",
                ),
                "6221000000027" to ProductLogic.VerdictPatch(),
            ),
        )
        assertEquals(3, out.size)
        assertEquals("no", out[0].verdict)
        // The class follows the verdict: a row cleared to `no` must leave the boycott list it was on.
        assertEquals("reviewed", out[0].classification)
        assertEquals("https://example.org/row", out[0].source)
        assertEquals("2026-12-21", out[0].verifiedAt)
        assertEquals("كوكاكولا 330 مل", out[0].name)
        // A patch with no fields, and a row with no gtin, come back exactly as they were.
        assertEquals("no", out[1].verdict)
        assertEquals("reviewed", out[1].classification)
        // A `yes` verdict moves a row into the list, and the display-only sourceStatus rides along untouched.
        val listed = ProductLogic.applyVerdicts(
            listOf(product(gtin = "6221000000034", classification = "reviewed")),
            mapOf("6221000000034" to ProductLogic.VerdictPatch(verdict = "yes", sourceStatus = "explicit", source = "https://example.org/yes")),
        )
        assertEquals("listed", listed[0].classification)
        assertEquals("explicit", listed[0].sourceStatus)
        assertEquals("yes", out[2].verdict)
        // An empty pack is not a reason to rebuild the list.
        assertEquals(rows, ProductLogic.applyVerdicts(rows, emptyMap()))
    }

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

    @Test fun browsingOrderIsCategoryThenVerdictThenName() {
        val reviewedDrink = product(name = "أ عصير", gtin = null, classification = "reviewed")
        val listedDrink = product(name = "ب كولا", gtin = null, classification = "listed")
        val listedFood = product(name = "ج شوكولاتة", gtin = null, category = "food")
        val ordered = ProductLogic.filter(
            listOf(reviewedDrink, listedDrink, listedFood), "", "all", "all",
        )
        // Food section first; inside drinks, مقاطعة before مش في القائمة.
        assertEquals(listOf(listedFood, listedDrink, reviewedDrink), ordered)
    }

    @Test fun searchOrderPutsClosestNameFirst() {
        val contains = product(name = "عصير كوكاكولا", gtin = null)
        val prefix = product(name = "كوكاكولا زيرو", gtin = null)
        val exact = product(name = "كوكاكولا", gtin = null)
        val ordered = ProductLogic.filter(
            listOf(contains, prefix, exact), "كوكاكولا", "all", "all",
        )
        assertEquals(listOf(exact, prefix, contains), ordered)
    }

    @Test fun imageUrlComesFromTheRecordOnly() {
        assertEquals(
            "https://rafeeq-eg.pages.dev/product-logos/05449000000996.webp",
            ProductLogic.resolveImageUrl("/product-logos/05449000000996.webp"),
        )
        assertEquals(
            "https://example.com/x.webp",
            ProductLogic.resolveImageUrl("https://example.com/x.webp"),
        )
        assertEquals(null, ProductLogic.resolveImageUrl(null))
        assertEquals(null, ProductLogic.resolveImageUrl(""))
        assertEquals(null, ProductLogic.resolveImageUrl("http://example.com/x.webp"))
        assertEquals(null, ProductLogic.resolveImageUrl("javascript:alert(1)"))
    }

    @Test fun displayNameUsesWesternDigits() {
        assertEquals("تين 1 كيلو", ProductLogic.displayName("تين ١ كيلو"))
        assertEquals("أطياب 8 قطع", ProductLogic.displayName("أطياب ٨ قطع"))
    }

    @Test fun classificationCountsForChips() {
        val counts = ProductLogic.classificationCounts(
            listOf(
                product(),
                product(name = "أ", gtin = null, classification = "reviewed"),
                product(name = "ب", gtin = null, classification = "reviewed"),
            )
        )
        assertEquals(1 to 2, counts)
    }

    @Test fun categoryCountsFollowDisplayOrder() {
        val counts = ProductLogic.categoryCounts(
            listOf(product(), product(name = "أكل", category = "food"))
        )
        assertEquals(listOf("food" to 1, "drinks" to 1), counts)
    }
}
