package eg.rafeeq.app.ui.home

import java.util.Locale

object HomeTime {
    fun countdown(now: Long, target: Long): String {
        val seconds = ((target - now).coerceAtLeast(0L) + 999L) / 1000L
        return "%02d:%02d:%02d".format(Locale.US, seconds / 3600, seconds / 60 % 60, seconds % 60)
    }

    fun remaining(now: Long, start: Long?, target: Long): Float? {
        if (start == null || start >= target) return null
        return ((target - now).toDouble() / (target - start)).coerceIn(0.0, 1.0).toFloat()
    }

    fun occasion(hijri: String, friday: Boolean, reminder: String?): String? {
        val parts = hijri.trim().split("-")
        val day = parts.firstOrNull()?.toIntOrNull() ?: 0
        val month = parts.getOrNull(1)?.toIntOrNull()
        // A once-a-year occasion beats the weekly Friday line: Arafah, Ashura,
        // the white days or Ramadan falling on a Friday must not be hidden by it.
        val special = reminder?.takeIf { line ->
            listOf("عرفة", "عاشوراء", "تاسوعاء", "الأيام البيض", "رمضان")
                .any { line.contains(it) }
        }
        return when {
            month == 10 && day == 1 -> "عيد الفطر · كل سنة وأنتم طيبين"
            month == 12 && day in 10..13 -> "عيد الأضحى · كل سنة وأنتم طيبين"
            special != null -> special
            friday -> "جمعة مباركة · نور سورة الكهف"
            else -> reminder
        }
    }
}
