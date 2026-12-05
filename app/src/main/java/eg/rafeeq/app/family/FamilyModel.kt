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
    val vacMeta: Map<String, Map<String, String>> = emptyMap()
)

/** A manual medication entry. Rafeeq never invents a dose or a duration. */
data class FamilyMed(
    val id: String,
    val memberId: String,
    val name: String = "",
    val dose: String = "",
    val hrs: Int = 0,
    val total: Int = 0,
    val taken: Int = 0,
    val startAt: String? = null,
    val ongoing: Boolean = false,
    val stopped: Boolean = false,
    val doctor: String = "",
    val diag: String = ""
)

/** A logged temperature reading that can carry its own reminder. */
data class FeverEntry(
    val id: String,
    val memberId: String,
    val remindAt: String? = null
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
