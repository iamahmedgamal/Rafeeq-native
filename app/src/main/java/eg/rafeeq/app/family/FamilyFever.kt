package eg.rafeeq.app.family

import java.time.Instant

/**
 * Family.jsx:260-272 (addFever) and :309-313 (the unified fever and dose timeline). Record only: this
 * never interprets a reading.
 */
object FamilyFever {

    data class TimelineEvent(
        val id: String,
        val kind: String,
        val at: Instant,
        val title: String,
        val sub: String,
        val remindAt: String? = null
    )

    const val FEVER = "fever"
    const val DOSE = "dose"

    data class TemperaturePoint(val id: String, val celsius: Double, val at: Instant)

    /** Only actual, numeric and dated readings may become points on the temperature chart. */
    fun temperatureSeries(fevers: List<FeverEntry>): List<TemperaturePoint> = fevers.mapNotNull { fever ->
        val normalized = buildString {
            fever.temp.trim().forEach { char ->
                append(when (char) {
                    in '٠'..'٩' -> ('0'.code + (char.code - '٠'.code)).toChar()
                    in '۰'..'۹' -> ('0'.code + (char.code - '۰'.code)).toChar()
                    '٫', ',' -> '.'
                    else -> char
                })
            }
        }
        val value = normalized.toDoubleOrNull()?.takeIf { it.isFinite() }
        val at = FamilyPolicy.parseInstant(fever.at)
        if (value == null || at == null) null else TemperaturePoint(fever.id, value, at)
    }.sortedBy { it.at }

    /** A new reading, with the re-check reminder only when the user asked for one. */
    fun addFever(
        memberId: String,
        temp: String,
        note: String,
        remindHours: Int,
        now: Instant,
        id: String
    ): FeverEntry {
        val remindAt = if (remindHours > 0) now.plusSeconds(remindHours.toLong() * 3600L).toString() else ""
        return FeverEntry(
            id = id,
            memberId = memberId,
            remindAt = remindAt,
            temp = temp.trim(),
            note = note.trim(),
            at = now.toString()
        )
    }

    /** Fevers and logged doses in one list, newest first, capped the way the legacy screen caps it. */
    fun timeline(fevers: List<FeverEntry>, meds: List<FamilyMed>, limit: Int = 25): List<TimelineEvent> {
        val feverEvents = fevers.mapNotNull { fever ->
            val at = FamilyPolicy.parseInstant(fever.at) ?: return@mapNotNull null
            TimelineEvent(
                id = fever.id,
                kind = FEVER,
                at = at,
                title = "قياس حرارة: ${fever.temp}°C",
                sub = fever.note,
                remindAt = fever.remindAt?.takeIf { it.isNotBlank() }
            )
        }
        val doseEvents = meds.flatMap { med ->
            med.doseHistory.mapIndexedNotNull { index, iso ->
                val at = FamilyPolicy.parseInstant(iso) ?: return@mapIndexedNotNull null
                TimelineEvent(
                    id = "${med.id}_d_$index",
                    kind = DOSE,
                    at = at,
                    title = "جرعة دواء: ${med.name}",
                    sub = med.dose + if (med.doctor.isNotBlank()) " · د. ${med.doctor}" else ""
                )
            }
        }
        return (feverEvents + doseEvents).sortedByDescending { it.at }.take(limit)
    }

    /** Registering one dose: capped at the recorded total, history keeps the last 20 entries. */
    fun registerDose(med: FamilyMed, now: Instant): FamilyMed {
        if (med.stopped) return med
        val taken = if (med.ongoing) med.taken + 1 else minOf(med.total, med.taken + 1)
        val history = (med.doseHistory + now.toString()).takeLast(20)
        return med.copy(taken = taken, doseHistory = history)
    }
}
