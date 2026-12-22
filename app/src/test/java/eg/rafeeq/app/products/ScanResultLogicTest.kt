package eg.rafeeq.app.products

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The scan result screen's rules, proven without a screen: a verdict never travels
 * alone, and a missing source or date is said out loud instead of left blank.
 */
class ScanResultLogicTest {

    @Test
    fun aListedProductCarriesItsSourceAndDate() {
        val view = ScanResultLogic.view(
            ScanFacts(
                code = "6221012345678",
                productName = "شاي العروسة",
                brand = "العروسة",
                listed = true,
                source = "https://example.org/list",
                verifiedAt = "2026-12-05",
                verdictBasis = "source",
                sourceStatus = "explicit",
            ),
        )
        assertEquals(ScanTone.LISTED, view.tone)
        assertEquals(EvidenceKind.PUBLISHED_PAGE, view.evidence)
        assertEquals(ListingBasis.STATED, view.listingBasis)
        assertEquals("https://example.org/list", view.source)
        assertEquals("2026-12-05", view.verifiedAt)
        assertEquals(EvidenceNote.NONE, view.evidenceNote)
        assertTrue(ScanResultLogic.showsVerdict(view))
    }

    @Test
    fun aReviewedProductIsNotCleanJustBecauseItIsNotOnTheList() {
        val view = ScanResultLogic.view(
            ScanFacts(
                code = "6221099999999",
                productName = "منتج",
                listed = false,
                source = "https://example.org/list",
                verifiedAt = "2026-12-05",
                sourceStatus = "absent",
            ),
        )
        assertEquals(ScanTone.REVIEWED, view.tone)
        // The verdict rests on the brand's absence from the published list — the screen says that.
        assertEquals(ListingBasis.ABSENT, view.listingBasis)
        assertEquals(EvidenceNote.ABSENT_FROM_LIST, view.evidenceNote)
    }

    @Test
    fun aDecisionWithNoPageIsLabelledAsADecision() {
        val view = ScanResultLogic.view(
            ScanFacts(code = "6221011122233", productName = "منتج", listed = true, verdictBasis = "decision", verifiedAt = "2026-11-30"),
        )
        assertEquals(EvidenceKind.RECORDED_DECISION, view.evidence)
        assertEquals(EvidenceNote.DECISION_ONLY, view.evidenceNote)
        assertNull(view.source)
    }

    @Test
    fun aVerdictWithNoBasisAndNoDateSaysSo() {
        val view = ScanResultLogic.view(ScanFacts(code = "6221011122244", productName = "منتج", listed = true))
        assertEquals(EvidenceKind.NONE, view.evidence)
        assertEquals(EvidenceNote.NO_BASIS, view.evidenceNote)
    }

    @Test
    fun aCodeWithNoSourceButADateIsNotSilentAboutTheSource() {
        val view = ScanResultLogic.view(
            ScanFacts(code = "6221011122255", productName = "منتج", listed = false, verdictBasis = "source", verifiedAt = "2026-12-01"),
        )
        // verdictBasis says "source" but no URL was recorded: the screen must not claim a page it cannot show.
        assertEquals(EvidenceKind.NONE, view.evidence)
        assertEquals(EvidenceNote.NO_BASIS, view.evidenceNote)
    }

    @Test
    fun aCodeNotInTheCatalogueGetsNoVerdictAtAll() {
        val view = ScanResultLogic.view(ScanFacts(code = "6221000000001"))
        assertEquals(ScanTone.NOT_IN_CATALOGUE, view.tone)
        assertFalse(ScanResultLogic.showsVerdict(view))
        assertEquals(EvidenceNote.NONE, view.evidenceNote)
    }

    @Test
    fun anUnusableCodeIsAScanningErrorNotAProductStatement() {
        val view = ScanResultLogic.view(
            ScanFacts(code = "123", invalidReason = "الباركود لازم يكون 8 أو 12 أو 13 أو 14 رقم."),
        )
        assertEquals(ScanTone.INVALID, view.tone)
        assertFalse(ScanResultLogic.showsVerdict(view))
        assertEquals("الباركود لازم يكون 8 أو 12 أو 13 أو 14 رقم.", view.invalidReason)
    }

    @Test
    fun thePrintedCodeIsWhatThePersonScanned() {
        assertEquals("6221012345678", ScanResultLogic.displayCode(" 6221-0123-45678 "))
        assertEquals("6221012345678", ScanResultLogic.displayCode("٦٢٢١٠١٢٣٤٥٦٧٨"))
    }

    @Test
    fun aCampaignTravelsWithItsOwnSource() {
        val view = ScanResultLogic.view(
            ScanFacts(
                code = "6221011122266",
                productName = "منتج",
                listed = true,
                source = "https://example.org/list",
                verifiedAt = "2026-12-05",
                campaign = "حملة المقاطعة العربية",
                campaignSource = "https://example.org/campaign",
                alternatives = listOf("بديل محلي"),
            ),
        )
        assertEquals("حملة المقاطعة العربية", view.campaign)
        assertEquals("https://example.org/campaign", view.campaignSource)
        assertEquals(listOf("بديل محلي"), view.alternatives)
    }
}
