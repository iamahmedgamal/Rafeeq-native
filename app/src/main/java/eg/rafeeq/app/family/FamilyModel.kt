package eg.rafeeq.app.family

import java.time.Instant

/** One household member (Family.jsx members[]). */
data class FamilyMember(
    val id: String,
    val name: String = "",
    val relation: String = "",
    val role: String? = null,
    val birthDate: String = "",
    val vaccines: List<String> = emptyList(),
    val vacMeta: Map<String, Map<String, String>> = emptyMap(),
    /** The emergency card fields, as EmergencyCard.jsx keeps them on the member. */
    val medicalCard: Map<String, String> = emptyMap()
)

/** A manual medication entry. Rafeeq never invents a dose or a duration. */
data class FamilyMed(
    val id: String,
    val memberId: String,
    val name: String = "",
    val dose: String = "",
    val hrs: Int = 0,
    /** The course length the prescriber gave, in days. Legacy stores it; without it the course line cannot be read back. */
    val days: Int = 0,
    val total: Int = 0,
    val taken: Int = 0,
    val startAt: String? = null,
    val ongoing: Boolean = false,
    val stopped: Boolean = false,
    val doctor: String = "",
    val diag: String = "",
    /** ISO times of the doses already taken, newest last (Family.jsx doseHistory). */
    val doseHistory: List<String> = emptyList()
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

/** One lab result, record only (Family.jsx:282-286). */
data class LabEntry(
    val id: String,
    val memberId: String,
    val name: String = "",
    val value: String = "",
    val min: String = "",
    val max: String = "",
    val date: String = "",
    val center: String = "",
    val note: String = "",
    val photo: String = ""
)

/** A logged temperature reading that can carry its own reminder. */
data class FeverEntry(
    val id: String,
    val memberId: String,
    val remindAt: String? = null,
    val temp: String = "",
    val note: String = "",
    val at: String = ""
)

data class VaccineRow(
    val id: String,
    val name: String = "",
    val method: String = "",
    val place: String = "",
    val supplement: Boolean = false
)

data class VaccineStage(
    val stage: String,
    val months: Int,
    val label: String,
    val mandatory: List<VaccineRow> = emptyList(),
    val optional: List<VaccineRow> = emptyList()
)

/** A scheduled reminder, built the same way the legacy screen builds it. */
data class ReminderItem(
    val memberId: String,
    val medId: String?,
    val key: String,
    val at: Instant,
    val title: String,
    val body: String
)

/** The next vaccine stage for the home card. */
data class NextStage(
    val stage: VaccineStage,
    val days: Int,
    val overdue: Boolean,
    val missed: Int,
    val missedStage: VaccineStage?
)
