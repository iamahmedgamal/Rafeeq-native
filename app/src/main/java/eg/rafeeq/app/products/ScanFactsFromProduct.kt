package eg.rafeeq.app.products

/**
 * The one place a catalogue row becomes the facts the scan screen prints. Kept
 * apart from the screen so the mapping is testable and so a field that the pack
 * leaves empty arrives as null — which the screen prints as «غير مسجّل» instead
 * of a blank line.
 *
 * `verdict` in the bundled pack is "yes" (on the list) or "no" (reviewed, not on
 * it); anything else is no verdict at all, and that is deliberately not a false.
 */
fun Product.toScanFacts(): ScanFacts = ScanFacts(
    code = gtin.orEmpty(),
    productName = name.takeIf { it.isNotBlank() },
    productNameEn = nameEn?.takeIf { it.isNotBlank() },
    brand = brand?.takeIf { it.isNotBlank() },
    category = category.takeIf { it.isNotBlank() },
    listed = when (verdict) {
        "yes" -> true
        "no" -> false
        else -> null
    },
    source = ProductSheetLogic.httpsUrl(source),
    verifiedAt = verifiedAt?.takeIf { it.isNotBlank() },
    verdictBasis = verdictBasis,
    sourceStatus = sourceStatus,
    reason = reason?.takeIf { it.isNotBlank() },
    campaign = campaign?.takeIf { it.isNotBlank() },
    campaignSource = campaignSource?.takeIf { it.isNotBlank() },
    alternatives = alternatives.mapNotNull { it.name.takeIf { n -> n.isNotBlank() } },
)

/** A scan result → the same facts, so the screen never has to know which branch produced it. */
fun BarcodeLogic.Lookup.toScanFacts(raw: String): ScanFacts = when (this) {
    is BarcodeLogic.Lookup.Found -> product.toScanFacts().copy(code = BarcodeLogic.clean(raw))
    is BarcodeLogic.Lookup.Unknown -> ScanFacts(code = code)
    is BarcodeLogic.Lookup.Invalid -> ScanFacts(code = raw, invalidReason = reason)
}
