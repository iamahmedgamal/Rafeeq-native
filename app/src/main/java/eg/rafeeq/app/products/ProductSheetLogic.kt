package eg.rafeeq.app.products

import eg.rafeeq.app.i18n.ProductsSearchAssistantChrome
import java.security.MessageDigest

/**
 * Product sheet («دليل المنتجات») — batch 2 pure logic, unit-tested without
 * Android. Everything here ports the legacy sheet contract verbatim:
 * `src/components/ProductSheet.jsx`, `src/utils/productRights.js`,
 * `src/utils/barcodeMiss.js`, and the licence notice in
 * `src/components/ProductsDirectory.jsx`.
 *
 * Truth rules:
 *  - a verdict is a sourced claim, never a ruling by the app: listed items
 *    say «مقاطعة» in red, reviewed items say «مش في قائمة المقاطعة» (Ahmed,
 *    2026-12-14: no bureaucratic listing wording). No hedge sentence sits under
 *    the badge (main, 20 Dec): «يمكن»/«غير مؤكد» take the verdict back;
 *  - absent fields hide their row — manufacture is missing on 341/375 and
 *    ownership on 358/375 in the bundled pack, so blanks must never print;
 *  - the campaign/reason block only shows for listed products (legacy:
 *    `classification !== 'unknown'`), even though reviewed rows also carry
 *    campaign text in the data;
 *  - alternatives keep the two distinct labels from batch 1.
 */
object ProductSheetLogic {

    /** One labelled fact row; only present values become rows. */
    data class SheetRow(val label: String, val value: String)

    private fun present(value: String?): String? =
        value?.trim()?.takeIf { it.isNotEmpty() && it != "null" }

    /**
     * Legacy barcode display: a 14-digit GTIN drops its leading zero. Only digits are a barcode: a brand-level record
     * carries its internal id in the same field (`name:bisco-misr-luxe-cocoa-biscuits`) and the sheet printed it under
     * «الباركود» (shot pv-brand, 20 Dec) — an id is not a code the person can scan.
     */
    fun barcodeText(gtin: String?): String =
        present(gtin)?.takeIf { value -> value.all { it in '0'..'9' } }
            ?.replace(Regex("^0(?=\\d{13}$)"), "") ?: ""

    /**
     * Fact rows in sheet order. Brand/parent are present on all 375 rows;
     * origin 311, manufacture 34, ownership 17 — absent rows hide.
     */
    fun rows(product: Product): List<SheetRow> = buildList {
        present(product.brand)?.let { add(SheetRow("العلامة", it)) }
        present(product.parent)?.let { add(SheetRow("الشركة الأم", it)) }
        present(product.origin)?.let { add(SheetRow("المنشأ", it)) }
        present(product.manufacture)?.let { add(SheetRow("بلد التصنيع", it)) }
        present(product.ownership)?.let { add(SheetRow("الملكية", it)) }
        add(SheetRow("التصنيف", ProductLogic.categoryLabel(product.category)))
        barcodeText(product.gtin).takeIf { it.isNotEmpty() }
            ?.let { add(SheetRow("الباركود", it)) }
    }

    val isListed: (Product) -> Boolean =
        { it.classification == ProductLogic.CLASS_LISTED }

    /**
     * Badge wording: «مقاطعة» or «مش مقاطعة» — nothing else.
     *
     * Ahmed (relayed by Instinct, 2026-12-19): a verdict is yes or no,
     * with its source; «غير مؤكد» is forbidden. A product with no settled
     * verdict gets NO badge at all (null here) — it stays in the directory
     * and in search exactly as before, unclassified by us and unlabelled.
     * English: "Boycotted" / "Not boycotted" for the two settled states.
     * Pure [english] flag instead of the chrome dictionary, because the
     * dictionary's «مقاطعة» -> "Boycott" is the filter-chip noun and must
     * not change; this stays unit-testable without the Strings global.
     */
    const val VERDICT_YES = "yes"
    const val VERDICT_NO = "no"

    /**
     * Badge wording: «مقاطعة» or «مش مقاطعة» — nothing else.
     *
     * The file states the verdict (`verdict: "yes" | "no"`), so the screen READS it instead of deriving one from
     * `classification` (main, 20 Dec: «الشاشة مبقتش تستنتج حاجة»). No verdict field — `unlisted`, or a row the
     * catalogue did not settle — gets NO badge (null here); it stays in the directory and in search, unlabelled.
     *
     * Ahmed (relayed by Instinct, 2026-12-19): a verdict is yes or no, with its source; «غير مؤكد» is forbidden.
     * English: "Boycotted" / "Not boycotted". Pure [english] flag instead of the chrome dictionary, because the
     * dictionary's «مقاطعة» -> "Boycott" is the filter-chip noun and must not change; this stays unit-testable
     * without the Strings global.
     */
    fun verdictLabel(product: Product, english: Boolean = false): String? =
        when (product.verdict.trim().lowercase()) {
            VERDICT_YES -> if (english) "Boycotted" else "مقاطعة"
            VERDICT_NO -> if (english) "Not boycotted" else "مش مقاطعة"
            else -> null
        }

    /** The badge's colour follows the same field the badge's words do, so the two can never disagree. */
    fun verdictIsBoycott(product: Product): Boolean =
        product.verdict.trim().lowercase() == VERDICT_YES

    /**
     * Where a verdict comes from, as the catalogue file writes it: `source` = the classification is copied from a
     * published page, `decision` = it is a decision recorded here. The two are different claims and the sheet never
     * lets one read as the other (review, 20 Dec). The link itself stays behind the header's sources icon, labelled
     * by [verdictSourceLabel], never as a link beside the row (Muse, 18 Dec).
     */
    const val BASIS_SOURCE = "source"
    const val BASIS_DECISION = "decision"

    /**
     * The sentence under the badge. Reviewed and unlisted both state the same fact - the product is not in the
     * lists we follow - with no «يمكن»/«غير مؤكد» hedge (main, 20 Dec): the badge already carries the verdict and
     * a sentence that takes it back leaves the person knowing nothing. Listed states the sourced-claim framing.
     * No settled verdict -> no badge and no note (null): the sheet shows
     * the product's facts and sources only, never an uncertain verdict.
     */
    fun verdictNote(product: Product, english: Boolean = false): String? =
        if (product.classification == ProductLogic.CLASS_UNLISTED) {
            // No badge, but the person is told why: the product is not in the lists we follow. Silence would read
            // as a clean bill, and a «غير مؤكد» chip is forbidden (Ahmed, 19 Dec) - this is the third state.
            if (english) "This product is not in the boycott lists we follow."
            else "المنتج ده مش في قوايم المقاطعة اللي بنتبعها."
        } else if (!isListed(product) && product.classification != ProductLogic.CLASS_REVIEWED) {
            null
        } else if (isListed(product)) {
            // Which claim this is, in words: a copied page and a decision recorded here are not the same thing,
            // and the link behind each sits in the sources sheet labelled by [verdictSourceLabel] (main, 20 Dec).
            when (product.verdictBasis?.trim()?.lowercase()) {
                BASIS_SOURCE -> if (english) {
                    "Copied from a published page, not a ruling by Rafeeq — the link is in Sources."
                } else {
                    "التصنيف منقول من صفحة منشورة، مش حكم من رفيق — رابطه في شيت المصادر."
                }
                BASIS_DECISION -> if (english) {
                    "A decision recorded by Rafeeq, not a published listing — its source is in Sources."
                } else {
                    "ده قرار مسجّل عندنا، مش تصنيف منقول من صفحة منشورة — مصدره في شيت المصادر."
                }
                else -> if (english) {
                    "This classification is reported, not a ruling by Rafeeq."
                } else {
                    "التصنيف منقول، مش حكم من رفيق."
                }
            }
        } else {
            // One factual line, no hedge (main, 20 Dec, from Ahmed's own words: «غير مؤكد دي ملهاش لازمة»).
            // A green badge saying «not on the list» next to a sentence saying «but maybe it is» cancels itself
            // and leaves the person knowing nothing. The badge carries the verdict; this line carries the fact.
            if (english) "This product is not in the boycott lists we follow."
            else "المنتج ده مش في قوايم المقاطعة اللي بنتبعها."
        }

    /** Label for the record's own link inside the sources sheet: it is the verdict's basis, so name it that. */
    fun verdictSourceLabel(product: Product, english: Boolean = false): String =
        when (product.verdictBasis?.trim()?.lowercase()) {
            BASIS_DECISION -> if (english) "Basis of the decision" else "مصدر القرار"
            BASIS_SOURCE -> if (english) "Basis of the verdict" else "مصدر الحكم"
            else -> if (english) "Source" else "المصدر"
        }

    /**
     * Research/source text (campaign reason, alternative reasons, the
     * consumer-rights checklist, origin/ownership values) stays Arabic
     * verbatim in English mode — never machine-translated — and is
     * explicitly labelled as Arabic source. Arabic mode shows no extra
     * label, and no label appears when the shown text carries no Arabic.
     */
    const val SOURCE_LABEL_EN = "Source note — Arabic"

    fun sourceLabel(english: Boolean, texts: Iterable<String?>): String? =
        if (english && texts.any { text ->
                text?.any { it in '\u0600'..'\u06FF' } == true
            }
        ) SOURCE_LABEL_EN else null

    /**
     * Legacy brand-level record note, when the record is the brand itself.
     *
     * The generated catalogue says so outright (`identity: "brand"` on the rows that stand for a brand, 12 of them),
     * and no row's name equals its brand — «بسكو مصر (بسكويت وويفر)» against "Bisco Misr" — so the old name-equals-
     * brand test meant the note could never appear (run 50619335184). The field wins; the name test stays for packs
     * that carry no identity.
     */
    fun isBrandLevelRecord(product: Product): Boolean {
        if (product.identity?.trim()?.lowercase() == "brand") return true
        val brand = present(product.brand) ?: return false
        return product.name.trim().equals(brand, ignoreCase = true)
    }

    const val BRAND_LEVEL_NOTE = "ده سجل على مستوى العلامة، مش منتج بعينه."

    /** Campaign block (reason + campaign + its source), listed only. */
    data class CampaignBlock(
        val reason: String?,
        val campaign: String?,
        val sourceUrl: String?,
    )

    /** Display wording only: the data's bureaucratic listing word never reaches the screen. */
    fun cleanReason(raw: String?): String? = present(raw)
        ?.replace(Regex("غير مدرج[ةه]? في دليل المقاطعة( الأولي)?( لحركة)?"), ProductsSearchAssistantChrome.tr("مش في قائمة المقاطعة"))
        ?.replace(Regex("غير مدرج[ةه]? في دليل"), ProductsSearchAssistantChrome.tr("مش في قائمة"))
        ?.replace(Regex("مدرج[ةه]? في دليل المقاطعة( الأولي)?( لحركة)?"), ProductsSearchAssistantChrome.tr("في قائمة المقاطعة"))
        ?.replace(Regex("مدرج[ةه]? في دليل"), ProductsSearchAssistantChrome.tr("في قائمة"))
        ?.replace("مدرجة", ProductsSearchAssistantChrome.tr("في القائمة"))
        ?.replace("مدرج", ProductsSearchAssistantChrome.tr("في القائمة"))

    fun campaignBlock(product: Product): CampaignBlock? {
        if (!isListed(product)) return null
        val reason = cleanReason(product.reason)
        val campaign = present(product.campaign)
        if (reason == null && campaign == null) return null
        return CampaignBlock(reason, campaign, httpsUrl(product.campaignSource))
    }

    /** Only https links open (legacy `isValidHttpsUrl`). */
    fun httpsUrl(raw: String?): String? =
        present(raw)?.takeIf { it.startsWith("https://") && it.length > 8 }

    fun sourceUrl(product: Product): String? = httpsUrl(product.source)

    /** Host shown next to a source link, www stripped (legacy sheet). */
    fun linkHost(url: String): String =
        url.removePrefix("https://").substringBefore("/").removePrefix("www.")

    fun verifiedAt(product: Product): String? = present(product.verifiedAt)

    // ---- Consumer rights, legacy-verbatim (productRights.js) ----

    const val CPA_HOTLINE = "19588"
    const val CPA_COMPLAINT_URL =
        "https://cpa.gov.eg/ar-eg/%D9%83%D9%8A%D9%81-%D8%AA%D8%AA%D9%82%D8%AF%D9%85-%D8%A8%D8%B4%D9%83%D9%88%D9%89"

    /** rightsChecklist() Arabic, verbatim. Checked against CPA 2026-11-28. */
    val RIGHTS_CHECKLIST: List<String> = listOf(
        ProductsSearchAssistantChrome.tr("احتفظ بفاتورة الشراء."),
        ProductsSearchAssistantChrome.tr("حاول تحل المشكلة وديًا مع مكان الشراء الأول."),
        ProductsSearchAssistantChrome.tr("لو ما اتحلتش، روح لأقرب جمعية لحماية المستهلك."),
        ProductsSearchAssistantChrome.tr("بعدها قدّم شكوى لجهاز حماية المستهلك (الخط الساخن {hotline}) وارفق صورة من الفاتورة.", mapOf("hotline" to CPA_HOTLINE)),
    )

    // ---- Licence notice, legacy-verbatim (ProductsDirectory.jsx) ----

    const val LICENCE_TITLE = "عن البيانات والمصادر والرخصة"
    const val OPEN_FOOD_FACTS_URL = "https://world.openfoodfacts.org"
    const val ODBL_URL = "https://opendatacommons.org/licenses/odbl/1-0/"
    const val OFF_NOTICE_URL =
        "https://rafeeq-eg.pages.dev/open-data/OPEN_FOOD_FACTS_NOTICE.md"

    /**
     * The directory licence paragraph, verbatim. Legacy links sit inside
     * the sentence; the sheet prints the text whole and the three links
     * under it, so no word of the notice changes.
     */
    val LICENCE_NOTICE =
        ProductsSearchAssistantChrome.tr("الدليل بيعرض المنتجات اللي ليها مصادر، وتاريخ مراجعتها، والبدائل المتاحة في كل سجل. ") +

            ProductsSearchAssistantChrome.tr("منتجات معندناش معلومات كفاية لتحديد موقفها، فمش بنحط عليها أي حكم. (الاسم والباركود والعلامة) فيها معلومات من ") +
            ProductsSearchAssistantChrome.tr("Open Food Facts (ومعاه مشروعيه الشقيقين: Open Beauty Facts و Open Products Facts)، ") +
            ProductsSearchAssistantChrome.tr("المتاحة تحت رخصة ODbL 1.0. ") +
            ProductsSearchAssistantChrome.tr("المقتطف المستخدم هنا متاح بنفس الرخصة (مشاركة بالمثل) من صفحة الإشعار.")

    val LICENCE_COVERAGE_NOTE =
        // main (21 Dec): the meaning is right, the wording read as defensive. One line, same fact:
        ProductsSearchAssistantChrome.tr("مالوش حكم = لسه ما قيّمناهوش.")

    // ---- Change report, legacy contract (productRights + barcodeMiss) ----

    /** Only the barcode goes to the existing review queue. */
    fun changeReportCode(product: Product): String {
        val code = (product.gtin ?: "").filter(Char::isDigit)
        return if (code.length in 8..14) code else ""
    }

    /**
     * The same rule for a bare code: digits only, 8 to 14 of them, or no target at all.
     *
     * The scan result offers the report on a barcode the catalogue does not know, and a misread is not a barcode:
     * a six-digit fragment would take one of the person's five daily reports and write a `barcodeMisses` document
     * keyed by the SHA-256 of a string nobody can scan again (main, 25 Dec, from the independent review).
     */
    fun codeReportTarget(code: String): ReportTarget? {
        val clean = BarcodeLogic.clean(code)
        if (clean.length !in 8..14) return null
        // No name, deliberately (main, 24-25 Dec): the barcode report carries the code only, which is what the
        // Data safety declaration and the privacy pages promise. The change-report path keeps its own name.
        return ReportTarget(clean, "")
    }

    data class ReportTarget(val code: String, val name: String)

    /** No usable barcode → no target → the sheet shows no report button. */
    fun changeReportTarget(product: Product): ReportTarget? {
        val code = changeReportCode(product)
        if (code.isEmpty()) return null
        return ReportTarget(code, reportName(product.name))
    }

    const val REPORT_NAME_MAX = 80

    /** One line, trimmed, capped; a bare number is not a name. */
    fun reportName(value: String?): String {
        val clean = (value ?: "").replace(Regex("\\s+"), " ").trim()
            .take(REPORT_NAME_MAX).trim()
        return if (clean.isNotEmpty() && !clean.matches(Regex("^[\\d\\s]+$"))) clean else ""
    }

    /** Firestore document id: SHA-256 hex of the code (create-only rule). */
    fun reportDocId(code: String): String =
        MessageDigest.getInstance("SHA-256")
            .digest(code.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }

    const val CHANGE_REPORT_DAILY_MAX = 5

    /** Device-side daily cap state, legacy `rfq_chg_rep` shape {day, n}. */
    data class ReportCapState(val day: String, val count: Int)

    /**
     * Take one of today's 5 slots. Legacy takes the slot before sending,
     * so a failed send still consumes it; kept verbatim so the queue
     * cannot be flooded by retrying.
     */
    fun takeReportSlot(
        state: ReportCapState?,
        today: String,
    ): Pair<Boolean, ReportCapState> {
        val current = if (state != null && state.day == today) state
            else ReportCapState(today, 0)
        if (current.count >= CHANGE_REPORT_DAILY_MAX) return false to current
        return true to current.copy(count = current.count + 1)
    }

    /** Report button + state wording, legacy sheet verbatim where it exists. */
    const val REPORT_BUTTON = "بلّغ إن فيه حاجة غلط في بيانات المنتج"
    const val REPORT_SENDING = "جارٍ التبليغ…"
    // The sentence used to say the report carried the product name and nothing about the person (main, 24 Dec).
    // Half of that was wrong: a report travels on the account that filed it. It now says what the payload really is -
    // account, barcode, time, and the product name on screen - and the privacy section says the same thing.
    const val REPORT_SENT =
        "وصل البلاغ. بيتبعت من حسابك، ومحتواه الباركود ووقت الإبلاغ واسم المنتج اللي على الشاشة."
    const val REPORT_LIMIT =
        "وصلنا الحد اليومي للبلاغات من الجهاز ده. جرّب تاني بكرة."
    const val REPORT_FAILED =
        "البلاغ ما اتبعتش. اتأكد من النت وجرّب تاني."

    /**
     * New wording, flagged: legacy sheet had no sign-in state (the queue
     * needs a real account; anonymous gets 'signin' from barcodeMiss and
     * the web sheet printed nothing). Native must say it honestly.
     */
    const val REPORT_SIGNIN =
        "البلاغ محتاج تسجيل دخول بحسابك الأول عشان يوصل لفريق المراجعة."
    const val REPORT_UNAVAILABLE =
        "التبليغ مش متاح دلوقتي من التطبيق."
}
