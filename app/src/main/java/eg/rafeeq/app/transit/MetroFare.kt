package eg.rafeeq.app.transit

import eg.rafeeq.app.i18n.TransitServicesChrome

/**
 * Metro fare tiers (pure logic, no UI).
 *
 * Count definition is the legacy one and must not change silently:
 * `count = steps.size`, inclusive of the boarding and alighting stations
 * (transfer counted once as a node). Maadi → Gamal Abdel Nasser → Stadium
 * is 17 by this definition and prices in the 15 EGP tier.
 *
 * Tiers as named on the operator's ticket page (mobilitycairo.com,
 * read 2026-12-11): 9 stations 10 EGP, 16 stations 12 EGP,
 * 23 stations 15 EGP, 39 stations 20 EGP. The top tier is named
 * «39 محطة» — not «أكتر من 23» as an old legacy comment had it; a route
 * longer than 39 stations still prices at the top tier, exactly as the
 * legacy solver did. Prices and thresholds are unchanged by this batch.
 *
 * That operator runs line 3 and the LRT only, so the tiers are documented
 * for line 3; lines 1 and 2 have no operator document behind them. The UI
 * therefore shows the same recorded tiers with a confirm-at-the-station
 * caution whenever a route touches line 1 or line 2, and never invents a
 * source for them.
 */
object MetroFare {

    /** Fare in EGP for an inclusive station [count]. Legacy thresholds, unchanged. */
    fun fareForCount(count: Int): Int = when {
        count <= 9 -> 10
        count <= 16 -> 12
        count <= 23 -> 15
        else -> 20
    }

    /** Tier name as the operator names it, e.g. «شريحة 39 محطة» for the top tier. */
    fun tierLabel(count: Int): String = when {
        count <= 9 -> TransitServicesChrome.tr("شريحة {n} محطات", mapOf("n" to 9))
        count <= 16 -> TransitServicesChrome.tr("شريحة {n} محطة", mapOf("n" to 16))
        count <= 23 -> TransitServicesChrome.tr("شريحة {n} محطة", mapOf("n" to 23))
        else -> TransitServicesChrome.tr("شريحة {n} محطة", mapOf("n" to 39))
    }

    /** All four tiers in one line, for display under the route summary. */
    // A getter (main, 24 Dec): the sentence used to freeze in the language the process started in.
    val TIERS_LINE: String
        get() = TransitServicesChrome.tr("شرائح التذاكر: 9 محطات 10 ج · 16 محطة 12 ج · 23 محطة 15 ج · 39 محطة 20 ج")

    /**
     * True when any leg of the route runs on line 1 or line 2, whose fares
     * have no operator document: the UI adds a confirm-at-the-station
     * caution. Line-3-only routes show the documented tiers as-is.
     * Line 4 is planned/under construction and already carries its own
     * planning warning in the UI, so it does not trigger this caution.
     */
    fun needsFareCaution(legLines: List<String?>): Boolean =
        legLines.any { it == "line1" || it == "line2" }
}
