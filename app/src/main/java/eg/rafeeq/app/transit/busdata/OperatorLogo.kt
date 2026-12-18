package eg.rafeeq.app.transit.busdata

/**
 * Logo placement rule (Ahmed, via Instinct 2026-12-12):
 * - Real operator logo only. Never an invented substitute, monogram,
 *   generic icon, or placeholder mark.
 * - Design first: a logo enters only where it looks right; absence is
 *   acceptable and needs no filler.
 * - Placement is the operator page / section header ONLY. List rows stay
 *   clean text; a logo that crowds a row is removed, not shrunk.
 *
 * Verified usable (collected Instinct side): Cairo Metro, Green Bus,
 * Mwasalat Misr (app icon only — their site serves raw PHP), Blue Bus.
 * No official CTA logo exists, so the CTA section runs without one.
 * Microbus companies are unnamed in the official file, so no logo.
 * Asset files land via checkout; this registry never blocks on them.
 */
enum class LogoPlacement { HEADER_ONLY }

data class OperatorLogoEntry(
    val operatorKey: String,
    val operatorNameAr: String,
    /** Bundled asset path, e.g. "logos/cairo_metro.png". Null = none. */
    val assetPath: String?,
    val sourceUrl: String?,
    val verified: Boolean,
    val placement: LogoPlacement = LogoPlacement.HEADER_ONLY,
)

/**
 * Display gate: returns the asset path only for a verified real logo.
 * Unverified or absent returns null and the header renders text only —
 * no placeholder, no substitute mark, no empty box reserved.
 */
fun OperatorLogoEntry?.headerLogoAsset(): String? =
    this?.takeIf { it.verified && !it.assetPath.isNullOrBlank() }?.assetPath

object OperatorLogoRegistry {
    private val entries = listOf(
        OperatorLogoEntry(
            operatorKey = "cairo_metro",
            operatorNameAr = "مترو القاهرة",
            assetPath = "logos/cairo_metro.png",
            sourceUrl = null,
            verified = true,
        ),
        OperatorLogoEntry(
            operatorKey = "green_bus",
            operatorNameAr = "جرين باص",
            assetPath = "logos/green_bus.png",
            sourceUrl = null,
            verified = true,
        ),
        OperatorLogoEntry(
            operatorKey = "mwasalat_misr",
            operatorNameAr = "مواصلات مصر",
            // App icon only; operator site is broken (raw PHP).
            assetPath = "logos/mwasalat_misr.png",
            sourceUrl = null,
            verified = true,
        ),
        OperatorLogoEntry(
            operatorKey = "blue_bus",
            operatorNameAr = "بلو باص",
            assetPath = "logos/blue_bus.png",
            sourceUrl = null,
            verified = true,
        ),
        OperatorLogoEntry(
            operatorKey = "cta",
            operatorNameAr = "هيئة النقل العام",
            // No official logo: section runs without one, by decision.
            assetPath = null,
            sourceUrl = null,
            verified = false,
        ),
    )

    private val byKey = entries.associateBy { it.operatorKey }

    fun entry(operatorKey: String): OperatorLogoEntry? = byKey[operatorKey]

    /** Header logo asset for an operator, or null for text-only header. */
    fun headerLogo(operatorKey: String): String? = entry(operatorKey).headerLogoAsset()
}

/*
 * Header component usage (wiring notes for the section screens):
 * - SectionHeader(operatorKey, titleAr): if OperatorLogoRegistry
 *   .headerLogo(operatorKey) != null, draw that bundled asset once,
 *   fixed height, beside the title; else title alone, same layout.
 * - Never pass a logo into a list row composable; rows are text only.
 * - If the asset file is missing at runtime, fall back to text only —
 *   do not draw a placeholder while waiting for checkout assets.
 */
