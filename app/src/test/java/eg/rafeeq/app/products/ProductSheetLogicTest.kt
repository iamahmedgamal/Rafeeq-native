package eg.rafeeq.app.products

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.json.JSONObject
import org.junit.Test

class ProductSheetLogicTest {
    @Test fun barcodeDoesNotClearAnUnknownVerdict() {
        val missing = product(classification = "unknown").copy(verdict = "unknown")
        val result = BarcodeLogic.lookup(listOf(missing), "5449000000996") as BarcodeLogic.Lookup.Found
        assertNull(ProductSheetLogic.verdictLabel(result.product))
    }

    @Test fun reviewedWithoutEvidenceDoesNotTurnGreen() {
        val pending = product(classification = "reviewed").copy(verdict = "unknown")
        assertNull(ProductSheetLogic.verdictLabel(pending))
    }

    @Test fun preserveExplicitVerdictsAfterScan() {
        for (v in listOf("listed", "reviewed")) {
            val item = product(classification = v)
            val result = BarcodeLogic.lookup(listOf(item), "05449000000996") as BarcodeLogic.Lookup.Found
            assertEquals(if (v == "listed") "مقاطعة" else "مش مقاطعة", ProductSheetLogic.verdictLabel(result.product))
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

    @Test fun anIdIsNotABarcode() {
        // A brand-level record carries `name:bisco-misr-luxe-cocoa-biscuits` in the barcode field, and the sheet printed
        // it under «الباركود» (shot pv-brand, 20 Dec). Only digits are a code.
        assertEquals("", ProductSheetLogic.barcodeText("name:bisco-misr-luxe-cocoa-biscuits"))
        assertEquals("", ProductSheetLogic.barcodeText("abc"))
        assertEquals("5449000000996", ProductSheetLogic.barcodeText("05449000000996"))
        assertEquals("", ProductSheetLogic.barcodeText(null))
    }

    @Test fun theFileSaysWhenARowIsABrand() {
        // The catalogue marks its brand rows with `identity: "brand"` and no row's name equals its brand, so the note
        // never appeared (run 50619335184). The field decides; the name test stays for packs without it.
        assertTrue(
            ProductSheetLogic.isBrandLevelRecord(
                product(name = "بسكو مصر (بسكويت وويفر)").copy(identity = "brand"),
            ),
        )
        assertFalse(
            ProductSheetLogic.isBrandLevelRecord(
                product(name = "بسكو مصر (بسكويت وويفر)").copy(identity = "barcode"),
            ),
        )
    }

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
        // Ahmed, 2026-12-14: «مقاطعة» / «مش مقاطعة», never
        // «مدرج» / «تمت مراجعته».
        assertEquals("مقاطعة", ProductSheetLogic.verdictLabel(product()))
        val reviewed = product(classification = "reviewed")
        assertEquals("مش مقاطعة", ProductSheetLogic.verdictLabel(reviewed))
        assertFalse(ProductSheetLogic.verdictNote(product())?.contains("مدرج") == true)
        assertFalse(ProductSheetLogic.verdictNote(reviewed)?.contains("مدرج") == true)
        // The hedge is gone (main, 20 Dec): the note states the fact and nothing else.
        assertFalse(
            ProductSheetLogic.verdictNote(reviewed)
                ?.contains("مش معناه") == true
        )
        assertTrue(ProductSheetLogic.verdictNote(reviewed)?.contains("مش في قوايم المقاطعة") == true)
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
        assertFalse(
            "the licence notice keeps no hedge sentence",
            ProductSheetLogic.LICENCE_NOTICE.contains("مش معناه"),
        )
        assertTrue(ProductSheetLogic.isBrandLevelRecord(
            product(name = "Coca-Cola")
        ))
        assertFalse(ProductSheetLogic.isBrandLevelRecord(product()))
    }

    @Test fun verdictLabelEnglishSettledStatesOnly() {
        // Ahmed (relayed 2026-12-19): yes/no with source only — a product
        // with no settled verdict gets NO label in either language.
        assertEquals("Boycotted", ProductSheetLogic.verdictLabel(product(), english = true))
        assertEquals(
            "Not boycotted",
            ProductSheetLogic.verdictLabel(product(classification = "reviewed"), english = true),
        )
        assertNull(
            ProductSheetLogic.verdictLabel(
                product(classification = "unknown").copy(verdict = "unknown"), english = true,
            ),
        )
        // Reviewed without a settled "no" is no verdict, not "Not boycotted".
        assertNull(
            ProductSheetLogic.verdictLabel(
                product(classification = "reviewed").copy(verdict = "unknown"), english = true,
            ),
        )
    }

    @Test fun verdictNoteStatesTheFactWithNoHedge() {
        val listed = ProductSheetLogic.verdictNote(product(), english = true)
        assertTrue(listed?.contains("reported, not a ruling by Rafeeq") == true)
        // No «can't be sure» after the badge (main, 20 Dec): the badge carries the verdict, this line the fact.
        assertEquals(
            "This product is not in the boycott lists we follow.",
            ProductSheetLogic.verdictNote(product(classification = "reviewed"), english = true),
        )
        // No settled verdict: no note either — nothing uncertain is shown.
        assertNull(
            ProductSheetLogic.verdictNote(
                product(classification = "unknown").copy(verdict = "unknown"), english = true,
            ),
        )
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
            "مش مقاطعة",
            ProductSheetLogic.verdictLabel(states[1], english = false),
        )
        assertNull(ProductSheetLogic.verdictLabel(states[2], english = false))
        assertEquals(
            "التصنيف منقول، مش حكم من رفيق.",
            ProductSheetLogic.verdictNote(states[0], english = false),
        )
        assertEquals(
            "المنتج ده مش في قوايم المقاطعة اللي بنتبعها.",
            ProductSheetLogic.verdictNote(states[1], english = false),
        )
        assertNull(ProductSheetLogic.verdictNote(states[2], english = false))
    }

    @Test fun verdictFieldDrivesTheBadgeNotClassification() {
        // The file states the verdict; the screen reads it (main, 20 Dec). A row whose `verdict` disagrees with
        // `classification` follows `verdict`, and the badge's colour follows the same field.
        val saysNo = product(classification = "listed").copy(verdict = "no")
        assertEquals("مش مقاطعة", ProductSheetLogic.verdictLabel(saysNo))
        assertFalse(ProductSheetLogic.verdictIsBoycott(saysNo))
        val saysYes = product(classification = "reviewed").copy(verdict = "yes")
        assertEquals("مقاطعة", ProductSheetLogic.verdictLabel(saysYes))
        assertTrue(ProductSheetLogic.verdictIsBoycott(saysYes))
    }

    @Test fun reviewedRowFromTheGeneratedFileShowsItsBadge() {
        // The generated catalogue writes `verdict: "no"` on every reviewed row and the field carries no `verdict`
        // at all on unlisted rows. The reviewed badge used to be unreachable: this is the state that proved it.
        val reviewed = product(classification = "reviewed").copy(verdict = "no", verdictBasis = null)
        assertEquals("مش مقاطعة", ProductSheetLogic.verdictLabel(reviewed))
        assertEquals(
            "المنتج ده مش في قوايم المقاطعة اللي بنتبعها.",
            ProductSheetLogic.verdictNote(reviewed),
        )
        val unlisted = product(classification = "unlisted").copy(verdict = "unknown", verdictBasis = null)
        assertNull(ProductSheetLogic.verdictLabel(unlisted))
        assertEquals(
            "المنتج ده مش في قوايم المقاطعة اللي بنتبعها.",
            ProductSheetLogic.verdictNote(unlisted),
        )
    }

    @Test fun verdictNoteSaysWhetherItIsAPageOrADecision() {
        val fromSource = product().copy(verdictBasis = "source")
        val noteSource = ProductSheetLogic.verdictNote(fromSource)!!
        assertTrue(noteSource.contains("منقول من صفحة منشورة"))
        assertTrue(noteSource.contains("شيت المصادر"))
        assertEquals("مصدر الحكم", ProductSheetLogic.verdictSourceLabel(fromSource))
        val fromDecision = product().copy(verdictBasis = "decision")
        val noteDecision = ProductSheetLogic.verdictNote(fromDecision)!!
        assertTrue(noteDecision.contains("قرار مسجّل"))
        assertTrue(noteDecision.contains("شيت المصادر"))
        assertEquals("مصدر القرار", ProductSheetLogic.verdictSourceLabel(fromDecision))
        // No basis in the file: the older wording, which claims neither.
        assertEquals("المصدر", ProductSheetLogic.verdictSourceLabel(product().copy(verdictBasis = null)))
    }

    @Test fun bundledCatalogueStatesEveryVerdictItShows() {
        // The shipped file must carry the verdict and the page behind it — the screen no longer derives either.
        val roots = listOf("src/main/assets/", "app/src/main/assets/")
        val file = roots.map { java.io.File(it + ProductCatalog.ASSET) }.firstOrNull { it.isFile }
        assertNotNull("bundled " + ProductCatalog.ASSET + " not found", file)
        val items = JSONObject(file!!.readText()).getJSONArray("items")
        var listed = 0
        var reviewed = 0
        for (i in 0 until items.length()) {
            val row = items.getJSONObject(i)
            val classification = row.optString("classification")
            val verdict = row.optString("verdict")
            when (classification) {
                "listed" -> {
                    listed++
                    assertEquals("listed row " + row.optString("gtin") + " must say verdict yes", "yes", verdict)
                    assertTrue(
                        "listed row " + row.optString("gtin") + " must carry its published page",
                        row.optString("source").startsWith("https://"),
                    )
                    assertTrue(
                        "listed row " + row.optString("gtin") + " must say what it stands on",
                        row.optString("verdictBasis") in listOf("source", "decision"),
                    )
                }
                "reviewed" -> {
                    reviewed++
                    assertEquals("reviewed row must say verdict no", "no", verdict)
                }
            }
        }
        assertTrue("the catalogue must list some boycotted rows", listed > 0)
        assertTrue("the catalogue must review some rows", reviewed > 0)
    }

    @Test fun noHedgeSentenceSitsUnderTheVerdict() {
        // main, 20 Dec, from Ahmed's own words («غير مؤكد دي ملهاش لازمة»): a green «not on the list» badge next to
        // a sentence saying «but maybe it is» cancels itself. The strings that could put a hedge back under a badge
        // are scanned here, so the sentence cannot quietly return.
        val roots = listOf("src/main/java/", "app/src/main/java/")
        val files = listOf(
            "eg/rafeeq/app/products/ProductSheetLogic.kt",
            "eg/rafeeq/app/products/BarcodeLogic.kt",
            "eg/rafeeq/app/i18n/ProductsSearchAssistantChrome.kt",
        ).flatMap { rel -> roots.map { java.io.File(it + rel) } }.filter { it.isFile }
        assertEquals("the product sources must be found to be scanned", 3, files.size)
        val banned = listOf("مش معناه إنه مش مقاطعة", "does not mean it is not boycotted", "غير مؤكد")
        for (file in files) {
            // Comments may quote the ban (they explain it); only the strings that reach the screen are scanned.
            val shown = file.readLines()
                .filterNot { line ->
                    val t = line.trimStart()
                    t.startsWith("*") || t.startsWith("//") || t.startsWith("/*")
                }
                .joinToString("\n")
            for (phrase in banned) {
                assertFalse(
                    file.name + " still carries a hedge: " + phrase,
                    shown.contains(phrase),
                )
            }
        }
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

    @Test fun aMisreadIsNotABarcodeToReport() {
        // The scan result offers the report on a barcode the catalogue does not know. A misread reaches the same
        // screen with no verdict, so the code itself has to pass the rule the change-report path uses: digits only,
        // 8 to 14. Anything else gets no target, which is what keeps the button off the screen (main, 25 Dec).
        assertEquals("6221001234567", ProductSheetLogic.codeReportTarget("6221001234567")?.code)
        assertEquals("digits are taken from a scanned line", "6221001234567", ProductSheetLogic.codeReportTarget("6221 0012 34567")?.code)
        assertNull("a six-digit fragment is not a barcode", ProductSheetLogic.codeReportTarget("123456"))
        assertNull("fifteen digits is not a barcode", ProductSheetLogic.codeReportTarget("123456789012345"))
        assertNull("letters alone are not a barcode", ProductSheetLogic.codeReportTarget("abcdefgh"))
        assertNull("nothing is not a barcode", ProductSheetLogic.codeReportTarget(""))
    }
}
