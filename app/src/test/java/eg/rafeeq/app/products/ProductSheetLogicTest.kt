package eg.rafeeq.app.products

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ProductSheetLogicTest {
    @Test fun barcodeDoesNotClearAnUnknownVerdict() {
        val missing = product(classification = "unknown").copy(verdict = "unknown")
        val result = BarcodeLogic.lookup(listOf(missing), "5449000000996") as BarcodeLogic.Lookup.Found
        assertEquals("التصنيف غير مؤكد", ProductSheetLogic.verdictLabel(result.product))
    }

    @Test fun reviewedWithoutEvidenceDoesNotTurnGreen() {
        val pending = product(classification = "reviewed").copy(verdict = "unknown")
        assertEquals("التصنيف غير مؤكد", ProductSheetLogic.verdictLabel(pending))
    }

    @Test fun preserveExplicitVerdictsAfterScan() {
        for (v in listOf("listed", "reviewed")) {
            val item = product(classification = v)
            val result = BarcodeLogic.lookup(listOf(item), "05449000000996") as BarcodeLogic.Lookup.Found
            assertEquals(if (v == "listed") "مقاطعة" else "مش في قائمة المقاطعة", ProductSheetLogic.verdictLabel(result.product))
        }
    }


    private fun product(
        name: String = "كوكاكولا 330 مل",
        gtin: String? = "05449000000996",
        brand: String? = "Coca-Cola",
        classification: String = "listed",
        manufacture: String? = null,
        ownership: String? = null,
        campaign: String? = "دليل البدائل (albadeel.org)",
        reason: String? = "سبب التصنيف من المصدر",
        alternatives: List<ProductAlternative> = listOf(
            ProductAlternative("سبيرو سباتس", "https://www.spirospathis.com/", null)
        ),
    ): Product = Product(
        id = gtin, name = name, nameEn = "Coca-Cola 330ml Can", gtin = gtin,
        brand = brand, parent = "The Coca-Cola Company",
        origin = "الولايات المتحدة", manufacture = manufacture,
        ownership = ownership, classification = classification,
        verdict = if (classification == "listed") "yes" else "no",
        campaign = campaign, reason = reason,
        campaignSource = "https://albadeel.org/coca-cola/",
        source = "https://world.openfoodfacts.org/product/5449000000996",
        verifiedAt = "2026-12-01", category = "drinks",
        aliases = listOf("كولا"), alternatives = alternatives,
    )

    @Test fun absentRowsHide() {
        val labels = ProductSheetLogic.rows(product()).map { it.label }
        assertEquals(
            listOf("العلامة", "الشركة الأم", "المنشأ", "التصنيف", "الباركود"),
            labels,
        )
        val full = ProductSheetLogic.rows(
            product(manufacture = "مصر", ownership = "مجموعة HSA")
        ).map { it.label }
        assertTrue("بلد التصنيع" in full)
        assertTrue("الملكية" in full)
        // Blank and literal "null" hide too.
        val blank = ProductSheetLogic.rows(
            product(manufacture = "  ", ownership = "null")
        ).map { it.label }
        assertFalse("بلد التصنيع" in blank)
        assertFalse("الملكية" in blank)
    }

    @Test fun barcodeDisplayDropsLeadingZero() {
        assertEquals("5449000000996", ProductSheetLogic.barcodeText("05449000000996"))
        assertEquals("6223001234567", ProductSheetLogic.barcodeText("6223001234567"))
        assertEquals("", ProductSheetLogic.barcodeText(null))
    }

    @Test fun verdictWordingAndHedge() {
        // Ahmed, 2026-12-14: «مقاطعة» / «مش في قائمة المقاطعة», never
        // «مدرج» / «تمت مراجعته».
        assertEquals("مقاطعة", ProductSheetLogic.verdictLabel(product()))
        val reviewed = product(classification = "reviewed")
        assertEquals("مش في قائمة المقاطعة", ProductSheetLogic.verdictLabel(reviewed))
        assertFalse(ProductSheetLogic.verdictNote(product()).contains("مدرج"))
        assertFalse(ProductSheetLogic.verdictNote(reviewed).contains("مدرج"))
        assertTrue(
            ProductSheetLogic.verdictNote(reviewed)
                .contains("ده مش معناه إنه مش مقاطعة.")
        )
    }

    @Test fun campaignBlockListedOnly() {
        val block = ProductSheetLogic.campaignBlock(product())
        assertEquals("سبب التصنيف من المصدر", block?.reason)
        assertEquals("https://albadeel.org/coca-cola/", block?.sourceUrl)
        // Reviewed rows carry campaign text in the data; legacy hides it.
        assertNull(
            ProductSheetLogic.campaignBlock(product(classification = "reviewed"))
        )
        assertNull(
            ProductSheetLogic.campaignBlock(
                product(campaign = null, reason = null)
            )
        )
    }

    @Test fun alternativesLayersKeepDistinctLabels() {
        val layers = ProductLogic.alternativesLayers(product())
        assertEquals(2, layers.size)
        assertEquals(ProductLogic.INLINE_LABEL, layers[0].label)
        assertEquals("بدائل من نفس التصنيف", layers[1].label)
        // Category layer never shows for reviewed products.
        val reviewed = ProductLogic.alternativesLayers(
            product(classification = "reviewed", alternatives = emptyList())
        )
        assertTrue(reviewed.isEmpty())
    }

    @Test fun onlyHttpsLinksOpen() {
        assertEquals(
            "https://example.com/x",
            ProductSheetLogic.httpsUrl(" https://example.com/x "),
        )
        assertNull(ProductSheetLogic.httpsUrl("http://example.com/x"))
        assertNull(ProductSheetLogic.httpsUrl("javascript:alert(1)"))
        assertNull(ProductSheetLogic.httpsUrl(null))
        assertEquals(
            "openfoodfacts.org",
            ProductSheetLogic.linkHost("https://www.openfoodfacts.org/product/1"),
        )
    }

    @Test fun reportTargetNeedsUsableBarcode() {
        val target = ProductSheetLogic.changeReportTarget(product())
        assertEquals("05449000000996", target?.code)
        assertEquals("كوكاكولا 330 مل", target?.name)
        assertNull(ProductSheetLogic.changeReportTarget(product(gtin = null)))
        assertNull(ProductSheetLogic.changeReportTarget(product(gtin = "123")))
        // A bare-number name carries nothing.
        assertEquals("", ProductSheetLogic.reportName("5449000000996"))
        assertEquals(
            80, ProductSheetLogic.reportName("أ".repeat(120)).length,
        )
    }

    @Test fun reportDocIdIsSha256Hex() {
        // SHA-256("abc") — the create-only document id contract.
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            ProductSheetLogic.reportDocId("abc"),
        )
    }

    @Test fun dailyCapFivePerDay() {
        var state: ProductSheetLogic.ReportCapState? = null
        repeat(5) {
            val (allowed, next) =
                ProductSheetLogic.takeReportSlot(state, "2026-12-11")
            assertTrue(allowed)
            state = next
        }
        val (sixth, _) = ProductSheetLogic.takeReportSlot(state, "2026-12-11")
        assertFalse(sixth)
        // Next day resets.
        val (tomorrow, reset) =
            ProductSheetLogic.takeReportSlot(state, "2026-12-12")
        assertTrue(tomorrow)
        assertEquals(1, reset.count)
    }

    @Test fun legalWordingVerbatim() {
        assertEquals(4, ProductSheetLogic.RIGHTS_CHECKLIST.size)
        assertTrue(
            ProductSheetLogic.RIGHTS_CHECKLIST.last().contains("19588")
        )
        assertTrue(ProductSheetLogic.LICENCE_NOTICE.contains("ODbL 1.0"))
        assertTrue(
            ProductSheetLogic.LICENCE_NOTICE
                .contains("عدم ظهور منتج كمقاطعة مش معناه إنه مش مقاطعة.")
        )
        assertTrue(ProductSheetLogic.isBrandLevelRecord(
            product(name = "Coca-Cola")
        ))
        assertFalse(ProductSheetLogic.isBrandLevelRecord(product()))
    }

    @Test fun verdictLabelEnglishThreeStates() {
        // Muse decision, 2026-12-17: "Boycotted" / "Not boycotted", and
        // the unconfirmed state must never read as a clean bill.
        assertEquals("Boycotted", ProductSheetLogic.verdictLabel(product(), english = true))
        assertEquals(
            "Not boycotted",
            ProductSheetLogic.verdictLabel(product(classification = "reviewed"), english = true),
        )
        val unconfirmed = ProductSheetLogic.verdictLabel(
            product(classification = "unknown").copy(verdict = "unknown"), english = true,
        )
        assertEquals("Not on the boycott list — not confirmed", unconfirmed)
        assertFalse(unconfirmed == "Not boycotted")
        // Reviewed without a settled "no" is unconfirmed, not "Not boycotted".
        assertEquals(
            unconfirmed,
            ProductSheetLogic.verdictLabel(
                product(classification = "reviewed").copy(verdict = "unknown"), english = true,
            ),
        )
    }

    @Test fun verdictNoteEnglishKeepsHedge() {
        val listed = ProductSheetLogic.verdictNote(product(), english = true)
        assertTrue(listed.contains("reported, not a ruling by Rafeeq"))
        val reviewed = ProductSheetLogic.verdictNote(
            product(classification = "reviewed"), english = true,
        )
        assertTrue(reviewed.contains("that doesn't mean it isn't boycotted"))
        val unconfirmed = ProductSheetLogic.verdictNote(
            product(classification = "unknown").copy(verdict = "unknown"), english = true,
        )
        assertTrue(unconfirmed.contains("enough data to confirm"))
        assertTrue(unconfirmed.contains("that doesn't mean it isn't boycotted"))
    }

    @Test fun arabicVerdictUnchangedByEnglishFlag() {
        // Default and explicit arabic are byte-identical to the settled
        // Arabic wording for every state.
        val states = listOf(
            product(),
            product(classification = "reviewed"),
            product(classification = "unknown").copy(verdict = "unknown"),
        )
        for (state in states) {
            assertEquals(
                ProductSheetLogic.verdictLabel(state),
                ProductSheetLogic.verdictLabel(state, english = false),
            )
            assertEquals(
                ProductSheetLogic.verdictNote(state),
                ProductSheetLogic.verdictNote(state, english = false),
            )
        }
        assertEquals("مقاطعة", ProductSheetLogic.verdictLabel(states[0], english = false))
        assertEquals(
            "مش في قائمة المقاطعة",
            ProductSheetLogic.verdictLabel(states[1], english = false),
        )
        assertEquals(
            "التصنيف غير مؤكد",
            ProductSheetLogic.verdictLabel(states[2], english = false),
        )
        assertEquals(
            "التصنيف منقول، مش حكم من رفيق.",
            ProductSheetLogic.verdictNote(states[0], english = false),
        )
        assertEquals(
            "مش موجود في قائمة المقاطعة عندنا. ده مش معناه إنه مش مقاطعة.",
            ProductSheetLogic.verdictNote(states[1], english = false),
        )
        assertEquals(
            "مفيش بيانات كفاية لتأكيد التصنيف.",
            ProductSheetLogic.verdictNote(states[2], english = false),
        )
    }

    @Test fun sourceLabelEnglishOnlyForArabicSource() {
        assertEquals(
            "Source note — Arabic",
            ProductSheetLogic.sourceLabel(english = true, listOf("سبب من المصدر")),
        )
        // Arabic mode shows nothing extra.
        assertNull(ProductSheetLogic.sourceLabel(english = false, listOf("سبب من المصدر")))
        // All-Latin source text needs no Arabic label.
        assertNull(ProductSheetLogic.sourceLabel(english = true, listOf("Coca-Cola", null)))
        assertNull(ProductSheetLogic.sourceLabel(english = true, emptyList()))
    }
}
