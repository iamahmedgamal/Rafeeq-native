package eg.rafeeq.app.products

import org.junit.Assert.*
import org.junit.Test

class ProductLookupSafetyTest {
    private fun row(code: String? = "05449000000996", verdict: String = "unknown") = Product(
        id = "fixture", name = "Fixture", nameEn = null, gtin = code, brand = "Fixture",
        parent = null, origin = null, manufacture = null, ownership = null,
        classification = if (verdict == "yes") "listed" else if (verdict == "no") "reviewed" else "unlisted",
        verdict = verdict, campaign = null, reason = null, campaignSource = null,
        source = null, verifiedAt = null, category = "food", aliases = emptyList(), alternatives = emptyList(),
    )

    @Test fun manualAndCameraHaveSameBarcodeIdentity() {
        val catalog = listOf(row())
        assertTrue(BarcodeLogic.lookup(catalog, "https://test.invalid/5449000000996") is BarcodeLogic.Lookup.Invalid)
        assertTrue(BarcodeLogic.lookup(catalog, "reference 5449000000996") is BarcodeLogic.Lookup.Invalid)
        assertFalse(BarcodeLogic.mod10Valid("٠٠٠٠٠٠٠٠"))
        assertFalse(BarcodeLogic.mod10Valid("00000000"))
        val raw = "5449000000996"
        val result = BarcodeLogic.lookup(catalog, raw)
        assertTrue(result is BarcodeLogic.Lookup.Found)
        assertEquals(raw, result.toScanFacts(raw).code)
        assertEquals(ScanTone.KNOWN_NO_VERDICT, ScanResultLogic.view(result.toScanFacts(raw)).tone)
        assertFalse(ScanResultLogic.showsVerdict(ScanResultLogic.view(result.toScanFacts(raw))))
    }

    @Test fun ambiguousBarcodeNeverChoosesFirstVerdict() {
        assertTrue(BarcodeLogic.lookup(listOf(row(verdict = "no"), row("5449000000996", "yes")), "5449000000996")
            is BarcodeLogic.Lookup.Unknown)
    }

    @Test fun bothKindsOfBundledMarkAreWholeLogos() {
        assertTrue(ProductImageLogic.isBrandMarkPath("marks/company-abuauf.webp"))
        assertTrue(ProductImageLogic.isBrandMarkPath("brand-logos/brand-abuauf-light.webp"))
        assertFalse(ProductImageLogic.isBrandMarkPath("product-images/00000000000000.webp"))
        assertFalse(ProductImageLogic.isBrandMarkPath("marks/../private.webp"))
    }

    @Test fun identityCatalogueDoesNotSupplyVerdictProof() {
        val reviewed = row(verdict = "no")
        val off = row("5449000000996").copy(source = "https://world.openfoodfacts.org/product/5449000000996", verifiedAt = "2026-12-25")
        val merged = ProductMerge.merge(listOf(reviewed), listOf(off)).single()
        assertEquals("no", merged.verdict)
        assertNull(merged.source)
        assertNull(merged.verifiedAt)
        assertTrue(ProductSheetLogic.missingVerdictEvidence(merged))
    }

    @Test fun publisherUsesCanonicalIdAndNeverMixesOldEvidence() {
        val old = row(verdict = "yes").copy(source = "https://example.org/old", reason = "old", campaign = "old",
            campaignSource = "https://example.org/campaign", verifiedAt = "2026-12-01", verdictBasis = "source")
        val new = ProductLogic.VerdictPatch(verdict = "no", classification = "listed", source = "https://example.org/new")
        val changed = ProductLogic.applyVerdicts(listOf(old), mapOf("5449000000996" to new)).single()
        assertEquals("reviewed", changed.classification)
        assertEquals("no", changed.verdict)
        assertEquals("https://example.org/new", changed.source)
        assertNull(changed.reason)
        assertNull(changed.campaign)
        assertNull(changed.verifiedAt)
        assertNull(changed.verdictBasis)
        assertEquals(emptyList<String>(), ProductLogic.unmatchedGtins(listOf(old), mapOf("5449000000996" to new)))
    }

    @Test fun publisherRejectsInvalidOrRepeatedCanonicalIdentity() {
        val pack = ProductCatalog.parseVerdicts("""[
            {"gtin":"5449000000996","verdict":"yes","source":"https://example.org/a"},
            {"gtin":"05449000000996","verdict":"no","source":"https://example.org/b"},
            {"gtin":"5449000000990","verdict":"yes","source":"https://example.org/c"}
        ]""".trimIndent())
        assertTrue(pack.patches.isEmpty())
        assertEquals(2, pack.skipped.size)
        assertEquals("", ProductSheetLogic.barcodeText("10181035173"))
        assertNull(ProductSheetLogic.changeReportTarget(row("10181035173")))
    }
}
