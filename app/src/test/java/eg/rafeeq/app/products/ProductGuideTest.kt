package eg.rafeeq.app.products

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductGuideTest {

    private val samples by lazy {
        ProductCatalog.parse(
            """
            [
              {
                "gtin": "10181035173",
                "identity": "barcode",
                "name": "Moisture Boost Shampoo",
                "nameEn": "Moisture Boost Shampoo",
                "brand": "Palmer's",
                "classification": "listed",
                "verdictBasis": "source",
                "source": "https://palmers.com/pages/our-story",
                "verifiedAt": "2026-12-05",
                "verdict": "yes"
              },
              {
                "gtin": "1040500000079",
                "identity": "barcode",
                "name": "سودانية",
                "nameEn": "سودانية",
                "brand": "أبو عمر",
                "classification": "reviewed",
                "verifiedAt": "2026-12-19",
                "verdict": "no"
              },
              {
                "gtin": "1056077400556",
                "identity": "barcode",
                "name": "جبنة مينا سليمانية",
                "nameEn": "جبنة مينا سليمانية",
                "brand": "Slemish",
                "classification": "unlisted",
                "verifiedAt": "2026-12-15",
                "image": "https://images.openfoodfacts.org/images/products/105/607/740/0556/front_ar.3.400.jpg"
              }
            ]
            """.trimIndent()
        )
    }

    private val listed: Product
        get() = samples[0]

    private val reviewed: Product
        get() = samples[1]

    private val unlisted: Product
        get() = samples[2]

    @Test
    fun realProductNamesArePreserved() {
        assertEquals(
            "Moisture Boost Shampoo",
            ProductLogic.productTitle(listed),
        )

        assertEquals(
            "سودانية",
            ProductLogic.productTitle(reviewed),
        )

        assertEquals(
            "جبنة مينا سليمانية",
            ProductLogic.productTitle(unlisted),
        )
    }

    @Test
    fun realBrandsArePreserved() {
        assertEquals(
            "Palmer's",
            ProductLogic.displayBrand(listed),
        )

        assertEquals(
            "أبو عمر",
            ProductLogic.displayBrand(reviewed),
        )

        assertEquals(
            "Slemish",
            ProductLogic.displayBrand(unlisted),
        )
    }

    @Test
    fun barcodeCannotBecomeBrand() {
        samples.forEach { product ->
            val malformed = product.copy(
                brand = product.gtin,
            )

            assertNull(ProductLogic.displayBrand(malformed))
        }
    }

    @Test
    fun malformedLengthBarcodeCannotBecomeBrand() {
        val malformed = listed.copy(
            brand = "10181035173",
        )

        assertNull(ProductLogic.displayBrand(malformed))
    }

    @Test
    fun formattedBarcodeCannotBecomeBrand() {
        val malformed = reviewed.copy(
            brand = "1040 5000 0007 9",
        )

        assertNull(ProductLogic.displayBrand(malformed))
    }

    @Test
    fun dashedBarcodeCannotBecomeBrand() {
        val malformed = reviewed.copy(
            brand = "1040-5000-0007-9",
        )

        assertNull(ProductLogic.displayBrand(malformed))
    }

    @Test
    fun arabicIndicBarcodeCannotBecomeBrand() {
        val malformed = reviewed.copy(
            brand = "١٠٤٠٥٠٠٠٠٠٠٧٩",
        )

        assertNull(ProductLogic.displayBrand(malformed))
    }

    @Test
    fun paddedBarcodeCannotBecomeBrand() {
        val malformed = reviewed.copy(
            brand = BarcodeLogic.canonical(
                requireNotNull(reviewed.gtin)
            ),
        )

        assertNull(ProductLogic.displayBrand(malformed))
    }

    @Test
    fun missingAndBlankBrandsDoNotProduceSubtitles() {
        val missing = reviewed.copy(brand = null)
        val blank = reviewed.copy(brand = "    ")

        assertNull(ProductLogic.displayBrand(missing))
        assertNull(ProductLogic.displayBrand(blank))

        assertNull(ProductLogic.guideSubtitle(missing))
        assertNull(ProductLogic.guideSubtitle(blank))
    }

    @Test
    fun supplierCodeCannotBecomeBrand() {
        val malformed = reviewed.copy(
            brand = "3316993OH",
        )

        assertNull(ProductLogic.displayBrand(malformed))
    }

    @Test
    fun existingShortBrandMarksWithDigitsRemainNames() {
        listOf("V8", "7up", "u5", "B12", "HYALO4").forEach {
            val product = reviewed.copy(brand = it)

            assertEquals(
                it,
                ProductLogic.displayBrand(product),
            )
        }
    }

    @Test
    fun identicalBrandAndNameAreNotRepeated() {
        val product = reviewed.copy(
            brand = reviewed.name,
        )

        assertNull(ProductLogic.guideSubtitle(product))
    }

    @Test
    fun identicalLatinNameAndBrandAppearOnlyOnce() {
        val product = unlisted.copy(
            nameEn = unlisted.brand,
        )

        assertEquals(
            "Slemish",
            ProductLogic.guideSubtitle(product),
        )
    }

    @Test
    fun barcodeCannotBecomeFallbackTitle() {
        val product = reviewed.copy(
            name = requireNotNull(reviewed.gtin),
            brand = reviewed.gtin,
        )

        assertEquals(
            "منتج بدون اسم",
            ProductLogic.productTitle(product),
        )
    }

    @Test
    fun formattedBarcodeCannotBecomeFallbackTitle() {
        val product = reviewed.copy(
            name = "1040 5000 0007 9",
            brand = "1040-5000-0007-9",
        )

        assertEquals(
            "منتج بدون اسم",
            ProductLogic.productTitle(product),
        )
    }

    @Test
    fun validBrandRemainsAvailableForUnnamedProduct() {
        val product = reviewed.copy(
            name = requireNotNull(reviewed.gtin),
        )

        assertEquals(
            "منتج بدون اسم — أبو عمر",
            ProductLogic.productTitle(product),
        )

        assertNull(ProductLogic.guideSubtitle(product))
    }

    @Test
    fun reviewedProductDoesNotGetBoycottAlternatives() {
        assertTrue(
            ProductLogic.guideAlternatives(reviewed).isEmpty()
        )
    }

    @Test
    fun unlistedProductDoesNotGetBoycottAlternatives() {
        assertTrue(
            ProductLogic.guideAlternatives(unlisted).isEmpty()
        )
    }

    @Test
    fun noAlternativesMeansNoEmptyLayer() {
        assertTrue(
            ProductLogic.guideAlternatives(listed).isEmpty()
        )
    }

    @Test
    fun contradictoryVerdictDoesNotProduceBoycottSuggestions() {
        val inconsistent = listed.copy(
            verdict = "no",
        )

        assertTrue(
            ProductLogic.guideAlternatives(inconsistent).isEmpty()
        )
    }

    @Test
    fun existingNameSearchStillFindsRealArabicProduct() {
        val results = ProductLogic.filter(
            products = samples,
            query = "سودانية",
            classification = ProductLogic.CLASS_ALL,
            category = ProductLogic.CATEGORY_ALL,
        )

        assertEquals(listOf(reviewed), results)
    }

    @Test
    fun existingNameSearchStillFindsRealEnglishProduct() {
        val results = ProductLogic.filter(
            products = samples,
            query = "Moisture Boost Shampoo",
            classification = ProductLogic.CLASS_ALL,
            category = ProductLogic.CATEGORY_ALL,
        )

        assertEquals(listOf(listed), results)
    }

    @Test
    fun existingBrandSearchStillWorks() {
        val results = ProductLogic.filter(
            products = samples,
            query = "Slemish",
            classification = ProductLogic.CLASS_ALL,
            category = ProductLogic.CATEGORY_ALL,
        )

        assertEquals(listOf(unlisted), results)
    }

    @Test
    fun barcodeDigitsRemainSearchable() {
        val results = ProductLogic.filter(
            products = samples,
            query = requireNotNull(reviewed.gtin),
            classification = ProductLogic.CLASS_ALL,
            category = ProductLogic.CATEGORY_ALL,
        )

        assertEquals(listOf(reviewed), results)
    }

    @Test
    fun classificationCountsStillUseExistingPredicate() {
        assertEquals(
            1,
            ProductLogic.countFor(
                samples,
                ProductLogic.CLASS_LISTED,
            ),
        )

        assertEquals(
            1,
            ProductLogic.countFor(
                samples,
                ProductLogic.CLASS_REVIEWED,
            ),
        )

        assertEquals(
            1,
            ProductLogic.countFor(
                samples,
                "unclassified",
            ),
        )

        assertEquals(
            3,
            ProductLogic.countFor(
                samples,
                ProductLogic.CLASS_ALL,
            ),
        )
    }

    @Test
    fun displayHelpersDoNotMutateCatalogueValues() {
        val original = reviewed.copy(
            brand = reviewed.gtin,
        )

        val before = original.copy()

        ProductLogic.displayBrand(original)
        ProductLogic.productTitle(original)
        ProductLogic.guideSubtitle(original)
        ProductLogic.guideAlternatives(original)

        assertEquals(before, original)
        assertEquals(reviewed.gtin, original.brand)
        assertEquals(reviewed.gtin, original.gtin)
    }

    @Test
    fun actualBundledCatalogueContainsNoBarcodeDisplayBrands() {
        val products = readBundledCatalogue()

        assertTrue(products.isNotEmpty())

        products.forEach { product ->
            val brand = ProductLogic.displayBrand(product)
                ?: return@forEach

            val digits = BarcodeLogic.clean(brand)

            assertFalse(
                "Numeric brand for ${product.gtin}: $brand",
                digits.isNotEmpty() && brand.none { it.isLetter() },
            )

            assertFalse(
                "Code-like brand for ${product.gtin}: $brand",
                ProductLogic.isCodeLike(brand),
            )
        }
    }

    @Test
    fun actualBundledAlternativesComeOnlyFromExistingLayers() {
        val products = readBundledCatalogue()

        assertTrue(products.isNotEmpty())

        products.forEach { product ->
            val displayed = ProductLogic.guideAlternatives(product)
            val available = ProductLogic.alternativesLayers(product)

            if (
                product.classification != ProductLogic.CLASS_LISTED ||
                product.verdict != "yes"
            ) {
                assertTrue(
                    "Unexpected alternatives for ${product.gtin}",
                    displayed.isEmpty(),
                )
            }

            displayed.forEach { layer ->
                assertTrue(layer.items.isNotEmpty())

                val originalLayer = available.firstOrNull {
                    it.label == layer.label
                }

                assertNotNull(
                    "Unexpected alternatives layer: ${layer.label}",
                    originalLayer,
                )

                val sourceItems = requireNotNull(originalLayer).items

                layer.items.forEach { alternative ->
                    assertTrue(
                        "Alternative absent from original data: ${alternative.name}",
                        alternative in sourceItems,
                    )

                    assertTrue(alternative.name.isNotBlank())

                    assertFalse(
                        ProductLogic.isCodeLike(alternative.name)
                    )
                }
            }
        }
    }

    @Test
    fun categorySuggestionsRemainSeparatelyLabelled() {
        val products = readBundledCatalogue()

        val applicable = products.filter { product ->
            product.classification == ProductLogic.CLASS_LISTED &&
                product.verdict == "yes" &&
                ProductLogic.CATEGORY_ALTERNATIVES
                    .containsKey(product.category)
        }

        assertTrue(
            "No applicable listed products in bundled catalogue",
            applicable.isNotEmpty(),
        )

        applicable.forEach { product ->
            val layers = ProductLogic.guideAlternatives(product)

            // The category layer is not in the list row any more (Ahmed, 22 Dec 2026: the same three brands
            // repeated under every row of a 6669-product list). It stays in the detail sheet, which is what
            // alternativesLayers feeds.
            assertNull(
                "The row must not carry the category layer for ${product.gtin}",
                layers.firstOrNull { it.label == ProductLogic.CATEGORY_LABEL },
            )
            val categoryLayer = ProductLogic.alternativesLayers(product).firstOrNull {
                it.label == ProductLogic.CATEGORY_LABEL
            }
            assertNotNull("Missing category layer in the sheet for ${product.gtin}", categoryLayer)
            assertEquals(
                ProductLogic.CATEGORY_ALTERNATIVES[product.category],
                requireNotNull(categoryLayer).items,
            )
        }
    }

    @Test
    fun unlistedCatalogueRecordsRemainSearchableWithoutPromotion() {
        val products = readBundledCatalogue()

        val unlistedProducts = products.filter {
            it.classification == ProductLogic.CLASS_UNLISTED
        }

        assertTrue(unlistedProducts.isNotEmpty())

        val remainder = ProductLogic.filter(
            products = products,
            query = "",
            classification = "unclassified",
            category = ProductLogic.CATEGORY_ALL,
        )

        assertTrue(remainder.containsAll(unlistedProducts))

        unlistedProducts.forEach { product ->
            assertFalse(
                ProductLogic.matchesClassification(
                    product,
                    ProductLogic.CLASS_REVIEWED,
                )
            )

            assertFalse(
                ProductLogic.matchesClassification(
                    product,
                    ProductLogic.CLASS_LISTED,
                )
            )
        }
    }

    private fun readBundledCatalogue(): List<Product> {
        return bundledCatalogue
    }

    companion object {
        private val bundledCatalogue: List<Product> by lazy {
            val file = listOf(
                File("src/main/assets/${ProductCatalog.ASSET}"),
                File("app/src/main/assets/${ProductCatalog.ASSET}"),
            ).firstOrNull { it.isFile }

            requireNotNull(file) {
                "Missing bundled asset: ${ProductCatalog.ASSET}"
            }

            ProductCatalog.parse(
                file.readText(Charsets.UTF_8)
            )
        }
    }
}
