package eg.rafeeq.app.family

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** components/Family.jsx: the pure helpers the screen is built on. */
object FamilyLogic {

    data class Age(val months: Int, val label: String)

    /** Family.jsx:47-59. Whole months plus the legacy wording; a future date reads حديث الولادة. */
    fun calcAge(birthDate: String, today: LocalDate): Age {
        if (birthDate.isBlank()) return Age(0, "")
        val birth = runCatching { LocalDate.parse(birthDate) }.getOrNull() ?: return Age(0, "")
        if (birth.isAfter(today)) return Age(0, "حديث الولادة")
        var years = today.year - birth.year
        var months = today.monthValue - birth.monthValue
        var days = today.dayOfMonth - birth.dayOfMonth
        if (days < 0) {
            months--
            days += today.withDayOfMonth(1).minusDays(1).dayOfMonth
        }
        if (months < 0) {
            years--
            months += 12
        }
        val parts = mutableListOf<String>()
        if (years > 0) parts += "$years سنة"
        if (months > 0) parts += "$months شهر"
        if (years < 2 && (days > 0 || parts.isEmpty())) parts += "$days يوم"
        return Age(years * 12 + months, parts.joinToString(" و "))
    }

    /** The relations the screen treats as adult members (Family.jsx:78). */
    fun isAdultMember(member: FamilyMember?): Boolean =
        member != null && (listOf("شخصي", "الزوجة", "الزوج", "أم", "أب", "بالغ").contains(member.relation) || member.role == "adult")

    /** Family.jsx:57-61: an explicit start, else the timestamp inside the id, else now. */
    fun medStartOf(med: FamilyMed, now: Instant, zone: ZoneId = ZoneId.systemDefault()): Instant {
        val explicit = med.startAt
        if (!explicit.isNullOrBlank()) {
            val parsed = runCatching { Instant.parse(explicit) }.getOrNull()
                ?: runCatching { LocalDate.parse(explicit).atStartOfDay(zone).toInstant() }.getOrNull()
            if (parsed != null) return parsed
        }
        val digits = med.id.filter { it.isDigit() }
        val fromId = digits.toLongOrNull()
        return if (fromId != null) Instant.ofEpochMilli(fromId) else now
    }

    /** The next dose still ahead of [now], or null when the course is finished or stopped. */
    fun nextDoseOf(med: FamilyMed, now: Instant, zone: ZoneId = ZoneId.systemDefault()): Instant? {
        if (med.stopped) return null
        val start = medStartOf(med, now, zone).toEpochMilli()
        val maxDoses = if (med.ongoing) maxOf(med.total, med.taken + 30) else med.total
        var index = med.taken
        while (index < maxDoses) {
            val at = start + index.toLong() * med.hrs * 3_600_000L
            if (at > now.toEpochMilli()) return Instant.ofEpochMilli(at)
            index++
        }
        return null
    }

    data class ManualSchedule(val hrs: Int, val days: Int, val total: Int, val startAt: String)

    /**
     * utils/manualMedication.js: builds a new reminder only. Never applies clinical defaults or rewrites
     * saved records, so every refusal carries the legacy wording.
     */
    fun manualMedicationSchedule(hours: String?, days: String?, ongoing: Boolean, startAt: String?): ManualSchedule {
        val hrs = hours?.trim()?.toIntOrNull()
        if (hours.isNullOrBlank() || hrs == null || hrs < 1 || hrs > 24) {
            throw IllegalArgumentException("اكتب الفاصل بين التذكيرات من تعليمات الطبيب، عدد ساعات صحيح من 1 إلى 24. ده حد لتنظيم التذكير، مش توصية طبية.")
        }
        val duration = days?.trim()?.toIntOrNull()
        if (!ongoing && (days.isNullOrBlank() || duration == null || duration < 1 || duration > 90)) {
            throw IllegalArgumentException("اكتب مدة التذكير المسجلة عندك، من 1 إلى 90 يوم. رفيق مش بيختار مدة العلاج.")
        }
        val start = startAt?.let { runCatching { Instant.parse(it) }.getOrNull() }
            ?: throw IllegalArgumentException("حدد ميعاد أول تذكير حسب تعليماتك المسجلة.")
        val span = if (ongoing) 365 else duration!!
        val total = maxOf(1, Math.ceil((span * 24).toDouble() / hrs).toInt())
        return ManualSchedule(hrs, span, total, start.toString())
    }

    /** Months between two dates, used by the vaccination counts. */
    fun monthsBetween(birthDate: String, today: LocalDate): Int =
        if (birthDate.isBlank()) 0
        else runCatching { ChronoUnit.MONTHS.between(LocalDate.parse(birthDate), today).toInt() }.getOrDefault(0)
}
