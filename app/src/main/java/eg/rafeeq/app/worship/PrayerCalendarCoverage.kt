package eg.rafeeq.app.worship

import java.time.Instant

/** The background refresher must not mistake the next available row for today's prayer calendar. */
object PrayerCalendarCoverage {
    fun coversToday(calendar: List<PrayerDay>, todayKey: String): Boolean =
        calendar.any { it.dateKey == todayKey }

    /** Today's exact row in the validated provider zone, never the first available date. */
    fun currentDay(days: List<PrayerDay>, now: Instant): PrayerDay? {
        val zone = PrayerCalendar.zoneOf(days.firstOrNull()?.timezone) ?: return null
        val key = now.atZone(zone).toLocalDate().toString()
        return days.firstOrNull { it.dateKey == key }
    }
}
