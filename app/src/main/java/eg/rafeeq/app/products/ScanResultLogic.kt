package eg.rafeeq.app.products

/**
 * One scanned code → one screen's worth of facts, with no Android and no Compose
 * in the way, so the honesty rules below can be tested instead of trusted.
 *
 * The rule this file exists to keep: a verdict is never shown alone. Beside it
 * stands what the verdict rests on (a published page or a recorded decision), the
 * date it was read, and — when the catalogue has no source URL — the sentence that
 * says so, rather than a blank line that reads like a clean bill.
 */
enum class ScanTone {
    /** On the boycott list. */
    LISTED,
    /** Reviewed and not on the list. */
    REVIEWED,
    /** A valid barcode the catalogue does not carry: no verdict at all. */
    NOT_IN_CATALOGUE,
    /** Known product identity, no recorded verdict. Do not confuse it with a missing code. */
    KNOWN_NO_VERDICT,
    /** Not a usable GTIN: a typing or scanning error, not a statement about a product. */
    INVALID,
}

/** What a verdict rests on, said plainly. */
enum class EvidenceKind {
    /** A published page the catalogue read. */
    PUBLISHED_PAGE,
    /** A recorded decision, with no page behind it. */
    RECORDED_DECISION,
    /** Nothing recorded: the screen must say so. */
    NONE,
}

/** How the published list was read, when the catalogue knows. */
enum class ListingBasis {
    /** The source states the brand is not on the list. */
    STATED,
    /** The brand is missing from the published list, and the verdict rests on that absence. */
    ABSENT,
    /** Not recorded. */
    UNKNOWN,
}

/** The facts a catalogue row carries into the screen. Nulls are meaningful: they print as "not recorded". */
data class ScanFacts(
    val code: String,
    val productName: String? = null,
    val productNameEn: String? = null,
    val brand: String? = null,
    val category: String? = null,
    /** true when the row is on the list, false when reviewed and not on it, null when the code is not carried. */
    val listed: Boolean? = null,
    val source: String? = null,
    val verifiedAt: String? = null,
    /** "source" or "decision", as the pack records it. */
    val verdictBasis: String? = null,
    /** "explicit" or "absent", as the pack records it. */
    val sourceStatus: String? = null,
    val reason: String? = null,
    val campaign: String? = null,
    val campaignSource: String? = null,
    val alternatives: List<String> = emptyList(),
    /** Why a code was rejected as unusable, when it was. */
    val invalidReason: String? = null,
)

data class ScanView(
    val tone: ScanTone,
    val code: String,
    val productName: String?,
    val productNameEn: String?,
    val brand: String?,
    val category: String?,
    val evidence: EvidenceKind,
    val listingBasis: ListingBasis,
    /** The page the verdict was read from, or null when the catalogue has none. */
    val source: String?,
    /** The date the catalogue read it, or null when it did not record one. */
    val verifiedAt: String?,
    val reason: String?,
    val campaign: String?,
    val campaignSource: String?,
    val alternatives: List<String>,
    /** The sentence the screen must print when something is missing — never a blank line. */
    val evidenceNote: EvidenceNote,
    val invalidReason: String?,
)

/** What the screen says under the verdict when the evidence is incomplete. */
enum class EvidenceNote {
    NONE,
    /** No source page, but a recorded decision exists. */
    DECISION_ONLY,
    /** No source page and no decision: the verdict has no recorded basis at all. */
    NO_BASIS,
    /** The verdict rests on the brand's absence from the published list. */
    ABSENT_FROM_LIST,
    /** The date was never recorded. */
    NO_DATE,
}

object ScanResultLogic {

    fun view(facts: ScanFacts): ScanView {
        val tone = when {
            facts.invalidReason != null -> ScanTone.INVALID
            facts.listed == null && (facts.productName != null || facts.productNameEn != null) -> ScanTone.KNOWN_NO_VERDICT
            facts.listed == null -> ScanTone.NOT_IN_CATALOGUE
            facts.listed -> ScanTone.LISTED
            else -> ScanTone.REVIEWED
        }
        val evidence = when {
            facts.verdictBasis == "decision" -> EvidenceKind.RECORDED_DECISION
            facts.source != null -> EvidenceKind.PUBLISHED_PAGE
            else -> EvidenceKind.NONE
        }
        val listingBasis = when (facts.sourceStatus) {
            "explicit" -> ListingBasis.STATED
            "absent" -> ListingBasis.ABSENT
            else -> ListingBasis.UNKNOWN
        }
        val note = when {
            tone == ScanTone.INVALID || tone == ScanTone.NOT_IN_CATALOGUE || tone == ScanTone.KNOWN_NO_VERDICT -> EvidenceNote.NONE
            listingBasis == ListingBasis.ABSENT -> EvidenceNote.ABSENT_FROM_LIST
            evidence == EvidenceKind.NONE -> EvidenceNote.NO_BASIS
            evidence == EvidenceKind.RECORDED_DECISION && facts.source == null -> EvidenceNote.DECISION_ONLY
            facts.verifiedAt == null -> EvidenceNote.NO_DATE
            else -> EvidenceNote.NONE
        }
        return ScanView(
            tone = tone,
            code = facts.code,
            productName = facts.productName,
            productNameEn = facts.productNameEn,
            brand = facts.brand,
            category = facts.category,
            evidence = evidence,
            listingBasis = listingBasis,
            source = facts.source,
            verifiedAt = facts.verifiedAt,
            reason = facts.reason,
            campaign = facts.campaign,
            campaignSource = facts.campaignSource,
            alternatives = facts.alternatives,
            evidenceNote = note,
            invalidReason = facts.invalidReason,
        )
    }

    /**
     * The code the screen prints. A scanned UPC-A is shown as the digits that were
     * scanned, not the padded GTIN-14 the catalogue compares with: the person is
     * looking at the pack in their hand.
     */
    fun displayCode(raw: String): String {
        val out = StringBuilder(raw.length)
        for (ch in raw) {
            when (ch) {
                in '0'..'9' -> out.append(ch)
                in '٠'..'٩' -> out.append('0' + (ch - '٠'))
                in '۰'..'۹' -> out.append('0' + (ch - '۰'))
                else -> Unit
            }
        }
        return out.toString()
    }

    /** True when the screen must not show a verdict at all. */
    fun showsVerdict(view: ScanView): Boolean =
        view.tone == ScanTone.LISTED || view.tone == ScanTone.REVIEWED
}
