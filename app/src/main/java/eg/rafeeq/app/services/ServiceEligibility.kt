package eg.rafeeq.app.services

/** Eligibility guard for the nationally issued identity card, not the under-15 passport.
 * Cairo governorate 2025 and FRA 6 Jan 2025 confirm the statutory minimum of 15. */
object ServiceEligibility {
    const val FIRST_ID_CASE = "first-15-plus"
    const val RETIRED_ID_CASE = "first-under-15"
    const val FIRST_ID_LABEL = "بطاقة لأول مرة — 15 سنة فأكثر"
    const val ID_NOTICE = "أول بطاقة رقم قومي من سن 15 سنة فأكثر."

    fun isRetiredCase(serviceId: String, caseId: String?): Boolean =
        serviceId == "id-card" && caseId == RETIRED_ID_CASE

    fun savedCase(serviceId: String, caseId: String?): String? =
        caseId?.takeIf { !isRetiredCase(serviceId, it) }

    fun caseLabel(serviceId: String, caseId: String, label: String): String =
        if (serviceId == "id-card" && caseId == FIRST_ID_CASE) FIRST_ID_LABEL else label
}
