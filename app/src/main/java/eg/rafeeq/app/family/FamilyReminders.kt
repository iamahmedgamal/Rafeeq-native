package eg.rafeeq.app.family

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * utils/familyReminders.js buildFamilyItems, verbatim in behaviour. This is the one place family
 * reminder items are built; the screen schedules them through the existing bridge and the
 * rfq_rem_on / rfq_rem_names / rfq_med_grace_end keys. There is no second scheduler here.
 */
object FamilyReminders {

    fun buildFamilyItems(
        members: List<FamilyMember>,
        meds: List<FamilyMed>,
        fevers: List<FeverEntry>,
        showNames: Boolean,
        stages: List<VaccineStage>,
        now: Instant,
        zone: ZoneId = ZoneId.systemDefault()
    ): List<ReminderItem> {
        val items = mutableListOf<ReminderItem>()
        val nowMs = now.toEpochMilli()

        meds.forEach { med ->
            if (med.stopped) return@forEach
            val start = FamilyLogic.medStartOf(med, now, zone).toEpochMilli()
            val who = members.firstOrNull { it.id == med.memberId }?.name ?: ""
            val limit = if (med.ongoing) minOf(med.taken + 14, 365) else med.total
            var index = med.taken
            while (index < limit) {
                val at = start + index.toLong() * med.hrs * 3_600_000L
                if (at > nowMs) {
                    items += ReminderItem(
                        memberId = med.memberId,
                        medId = med.id,
                        key = "med:${med.id}:$index",
                        at = Instant.ofEpochMilli(at),
                        title = if (showNames && who.isNotEmpty()) "ميعاد دواء $who" else "تذكير دواء",
                        body = if (showNames) "${if (who.isNotEmpty()) "$who — " else ""}${med.name} (${med.dose})"
                        else "حان موعد جرعة دواء مسجلة في رفيق"
                    )
                }
                index++
            }
        }

        fevers.forEach { fever ->
            val raw = fever.remindAt
            if (raw.isNullOrBlank()) return@forEach
            val at = FamilyPolicy.parseInstant(raw) ?: return@forEach
            if (at.toEpochMilli() <= nowMs) return@forEach
            val who = members.firstOrNull { it.id == fever.memberId }?.name ?: ""
            items += ReminderItem(
                memberId = fever.memberId,
                medId = null,
                key = "fev:${fever.id}",
                at = at,
                title = if (showNames && who.isNotEmpty()) "تذكير قياس حرارة $who" else "تذكير قياس الحرارة",
                body = "حان موعد إعادة قياس الحرارة المسجل في سجل الأسرة."
            )
        }

        members.forEach { member ->
            stages.forEach { stage ->
                val missing = stage.months != 0 &&
                    stage.mandatory.any { !it.supplement && !member.vaccines.contains(it.id) }
                if (!missing) return@forEach
                if (member.birthDate.isBlank()) return@forEach
                val birth = runCatching { LocalDate.parse(member.birthDate) }.getOrNull() ?: return@forEach
                val due = FamilyDates.addMonthsClamped(birth, stage.months)
                val eve = FamilyDates.atLocal(due.minusDays(1), LocalTime.of(18, 0), zone)
                val day = FamilyDates.atLocal(due, LocalTime.of(9, 0), zone)
                val body = if (showNames) "موعد تطعيمات ${member.name} (${stage.label})"
                else "موعد تطعيمات الأسرة قرّب. افتح رفيق للتفاصيل."
                items += ReminderItem(member.id, null, "vac:${member.id}:${stage.stage}:e", eve, "تذكير تطعيمات", body)
                items += ReminderItem(member.id, null, "vac:${member.id}:${stage.stage}:d", day, "تذكير تطعيمات", body)
            }
        }
        return items
    }

    /** The screen's own scheduling decision: everything comes from these three stored switches. */
    const val KEY_REM_ON = "rfq_rem_on"
    const val KEY_REM_NAMES = "rfq_rem_names"
    const val KEY_MED_GRACE_END = "rfq_med_grace_end"
    const val GROUP = "fam"
}
