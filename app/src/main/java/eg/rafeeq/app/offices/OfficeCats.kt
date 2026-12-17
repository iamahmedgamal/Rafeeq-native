package eg.rafeeq.app.offices

/**
 * Which office category a service page's «أقرب مكتب» is filtered to, ported
 * line-for-line from web `src/utils/officeCats.js`. A service with no entry
 * has no category list, so its nearest-office opens the whole directory —
 * never a guessed category.
 */
object OfficeCats {
    private val BY_SERVICE = mapOf(
        "id-card" to "civil", "birth-cert" to "civil", "death-cert" to "civil",
        "family-record" to "civil", "id-lost" to "civil", "marriage-doc" to "civil",
        "address-change" to "civil", "criminal-record" to "civil",
        "driving" to "traffic", "driving-renew" to "traffic",
        "car-license-renewal" to "traffic", "vehicle-inspection-renew" to "traffic",
        "vehicle-license-lost" to "traffic", "vehicle-first-license" to "traffic",
        "vehicle-ownership-transfer" to "traffic", "traffic-fines" to "traffic",
        "tax-card" to "tax", "tax-card-extract" to "tax", "real-estate-tax" to "tax",
        "civil-case-filing-lawyer" to "courts", "case-inquiries-lawyer" to "courts"
    )

    /** Categories kept in the data but not shown until they carry a second dated source. */
    private val HIDDEN = setOf("courts")

    /** The visible category for a service, or null when the service has none (or it is hidden). */
    fun catFor(serviceId: String): String? = BY_SERVICE[serviceId]?.takeUnless { it in HIDDEN }

    /** Route the offices lane understands: «cat:<code>», validated against known category codes. */
    fun routeFor(serviceId: String): String? = catFor(serviceId)?.let { "cat:$it" }

    fun catFromRoute(route: String?): String? =
        route?.removePrefix("cat:")?.takeIf { route.startsWith("cat:") && it in OfficesLogic.CAT_LABELS && it !in HIDDEN }
}
