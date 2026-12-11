package eg.rafeeq.app.transit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FareDisplayLogicTest {

    private fun bus(vararg pairs: Pair<String, Any?>): JMap = linkedMapOf(*pairs)

    @Test fun verifiedFarePrintsWithSourceAndReviewDate() {
        val d = FareDisplayLogic.publicFare(
            bus(
                "fare" to "13 ج.م",
                "fareVerifiedAt" to "2026-12-09",
                "source" to "https://www.cairo.gov.eg/media/x.pdf",
            ),
        )
        assertEquals(FareDisplayLogic.State.VERIFIED, d.state)
        assertTrue(d.printsAmount)
        assertEquals(
            "المصدر: cairo.gov.eg · مراجعة 09/12/2026",
            d.sourceLine { it.split("-").reversed().joinToString("/") },
        )
    }

    @Test fun datedSourceFarePrintsAsPublishedPriceWithDocumentDate() {
        val d = FareDisplayLogic.publicFare(
            bus(
                "fare" to "19 ج.م عادي / 25 ج.م مكيف (وثيقة محافظة القاهرة 2026)",
                "source" to "https://www.cairo.gov.eg/media/nakl.pdf",
                "sourceDocumentDate" to "2026-03-12",
                "reviewedAt" to "2026-11-28",
            ),
        )
        assertEquals(FareDisplayLogic.State.DATED_SOURCE, d.state)
        assertEquals(FareDisplayLogic.DateKind.DOCUMENT, d.dateKind)
        assertEquals("2026-03-12", d.date)
        assertTrue(d.sourceLine { it }.startsWith("السعر المنشور في المصدر: cairo.gov.eg"))
    }

    @Test fun readDayPrintsLabelledAsReadDayNeverDocumentDate() {
        val d = FareDisplayLogic.publicFare(
            bus(
                "fare" to "19 ج.م",
                "source" to "https://www.cairo.gov.eg/media/nakl.pdf",
                "reviewedAt" to "2026-11-28",
            ),
        )
        assertEquals(FareDisplayLogic.State.DATED_SOURCE, d.state)
        assertEquals(FareDisplayLogic.DateKind.READ, d.dateKind)
        assertTrue(d.sourceLine { it }.contains("اتقرأت 2026-11-28"))
    }

    @Test fun fareOwnDocumentNeverBorrowsRouteDocumentDate() {
        val d = FareDisplayLogic.publicFare(
            bus(
                "fare" to "13",
                "source" to "https://www.cairo.gov.eg/route.pdf",
                "sourceDocumentDate" to "2025-10-20",
                "fareSource" to "https://www.cairo.gov.eg/fare.pdf",
                "fareSourceDocumentDate" to "2026-03-12",
                "fareSourceLabel" to "الخطوط العاملة على وسيلة الأتوبيس — محافظة القاهرة",
                "reviewedAt" to "2026-11-26",
            ),
        )
        assertEquals("2026-03-12", d.date)
        assertTrue(d.sourceName.contains("الخطوط العاملة"))
    }

    @Test fun noSourceOrNoDateHidesTheNumber() {
        // Fare text alone: no source, no date → label only.
        val bare = FareDisplayLogic.publicFare(bus("fare" to "19 ج.م"))
        assertEquals(FareDisplayLogic.State.UNVERIFIED, bare.state)
        assertFalse(bare.printsAmount)
        assertEquals("", bare.sourceLine { it })
        // Source without any date → still hidden (both are required).
        val noDate = FareDisplayLogic.publicFare(
            bus("fare" to "19 ج.م", "source" to "https://www.cairo.gov.eg/x.pdf"),
        )
        assertEquals(FareDisplayLogic.State.UNVERIFIED, noDate.state)
        // Date without a source → hidden.
        val noSource = FareDisplayLogic.publicFare(
            bus("fare" to "19 ج.م", "reviewedAt" to "2026-11-28"),
        )
        assertEquals(FareDisplayLogic.State.UNVERIFIED, noSource.state)
    }

    @Test fun unpublishedAndNotAnAmountNeverPrint() {
        assertEquals(
            FareDisplayLogic.State.UNPUBLISHED,
            FareDisplayLogic.publicFare(bus()).state,
        )
        assertEquals(
            "السعر غير منشور",
            FareDisplayLogic.publicFare(bus("fare" to "")).label,
        )
        val tariff = FareDisplayLogic.publicFare(
            bus(
                "fare" to "حسب التعريفة",
                "source" to "https://www.cairo.gov.eg/x.pdf",
                "reviewedAt" to "2026-11-28",
            ),
        )
        assertEquals(FareDisplayLogic.State.UNVERIFIED, tariff.state)
        assertFalse(tariff.printsAmount)
    }

    @Test fun hubConfirmedFarePrintsWithSourceNoteAndCheckedDate() {
        val hub = bus(
            "fare" to "تعريفة مارس 2026: بني سويف 80، المنيا 195",
            "fareConfirmed" to true,
            "verification" to linkedMapOf<String, Any?>(
                "status" to "official",
                "source" to "cairoRegional",
                "checkedAt" to "2026-12-09",
                "sourceNote" to "قرار محافظ القاهرة 4690 لسنة 2026 — اتقرأ 9 ديسمبر 2026",
                "sourceUrl" to "https://lexporta.com/law/3050704/",
            ),
        )
        val d = FareDisplayLogic.hubFare(hub)
        assertEquals(FareDisplayLogic.State.DATED_SOURCE, d.state)
        assertTrue(d.printsAmount)
        assertTrue(d.sourceLine { it }.contains("قرار محافظ القاهرة"))
        assertTrue(d.sourceLine { it }.contains("اتقرأت 2026-12-09"))
    }

    @Test fun hubWithheldAndUnconfirmedAmountsNeverPrint() {
        val withheld = FareDisplayLogic.hubFare(
            bus(
                "fare" to "حسب التعريفة",
                "fareConfirmed" to false,
                "fareWithheld" to linkedMapOf<String, Any?>("amounts" to "الجيزة 18"),
                "verification" to linkedMapOf<String, Any?>(
                    "source" to "elwatan", "checkedAt" to "2026-12-06",
                ),
            ),
        )
        assertFalse(withheld.printsAmount)
        // Digit amount without fareConfirmed → hidden, even with a source.
        val unconfirmed = FareDisplayLogic.hubFare(
            bus(
                "fare" to "الجيزة 18",
                "fareConfirmed" to false,
                "verification" to linkedMapOf<String, Any?>(
                    "source" to "elwatan",
                    "checkedAt" to "2026-12-06",
                    "sourceNote" to "خبر الوطن 10 مارس 2026",
                ),
            ),
        )
        assertEquals(FareDisplayLogic.State.UNVERIFIED, unconfirmed.state)
        assertFalse(unconfirmed.printsAmount)
    }
}
