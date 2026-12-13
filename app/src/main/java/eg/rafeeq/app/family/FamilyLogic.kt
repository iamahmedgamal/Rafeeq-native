package eg.rafeeq.app.family

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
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
    /** Family.jsx:389-393: the relation choices, in legacy order, with the one label that differs. */
    val RELATIONS = listOf("طفل", "طفلة", "الزوجة", "الزوج", "أب", "أم", "شخص بالغ", "أخرى")

    /** Family.jsx:384: the five values "صفتك في الأسرة" offers. */
    val SELF_ROLES = listOf("شخصي", "الزوج", "الزوجة", "أب", "أم")

    fun relationLabel(relation: String): String = if (relation == "شخص بالغ") "شخص بالغ / قريب" else relation

    /** Family.jsx:395: these two take a free-text relation instead of their own label. */
    fun takesCustomRelation(relation: String?): Boolean = relation == "شخص بالغ" || relation == "أخرى"

    fun isChildRelation(relation: String?): Boolean =
        listOf("طفل", "طفلة", "ابن", "ابنة").contains(relation)

    fun isAdultMember(member: FamilyMember?): Boolean =
        member != null && (listOf("شخصي", "الزوجة", "الزوج", "أم", "أب", "بالغ").contains(member.relation) || member.role == "adult")

    /** Months between two dates. */
    fun monthsBetween(birthDate: String, today: LocalDate): Int =
        if (birthDate.isBlank()) 0
        else runCatching { ChronoUnit.MONTHS.between(LocalDate.parse(birthDate), today).toInt() }.getOrDefault(0)
}
