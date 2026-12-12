package eg.rafeeq.app.family

/** One household member (Family.jsx members[]). */
data class FamilyMember(
    val id: String,
    val name: String = "",
    val relation: String = "",
    val role: String? = null,
    val birthDate: String = "",
    // The vaccine list, the dates against each vaccine and the emergency card a stored profile still carries are
    // read and written exactly as they are. The sections that collected them left the app on 12 Dec 2026, and a
    // member's own record is not the app's to rewrite: nothing here is shown, offered or scheduled any more, and
    // nothing here is dropped on the way through either.
    val vaccines: List<String> = emptyList(),
    /** The date and note recorded against each vaccine, kept exactly as a stored profile carries them. */
    val vacMeta: Map<String, Map<String, String>> = emptyMap(),
    val medicalCard: Map<String, String> = emptyMap()
)

/** One WHO reference row: age in months, weight range in kg, height range in cm. */
data class WhoRow(val m: Int, val wMin: Double, val wMax: Double, val hMin: Double, val hMax: Double)

/** One growth measurement (Family.jsx:276-280). Numbers are stored as recorded. */
data class GrowthEntry(
    val id: String,
    val memberId: String,
    val date: String = "",
    val w: Double = 0.0,
    val h: Double = 0.0,
    val head: Double = 0.0
)
