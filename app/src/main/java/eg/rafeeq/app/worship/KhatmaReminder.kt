package eg.rafeeq.app.worship

import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import eg.rafeeq.app.i18n.WorshipChrome

/**
 * The optional daily khatma reminder (Worship.jsx:1318-1324): a time, a notification at that time every
 * day, and the copy the notification carries. Pure, so the "today or tomorrow" rule is testable.
 */
object KhatmaReminder {
    const val NOTIF_ID = 7001
    val TITLE get() = WorshipChrome.tr("وردك اليومي من القرآن")
    val BODY get() = WorshipChrome.tr("خد دقايق النهاردة لوردك. ربنا يتقبل منك.")
    val UNSCHEDULED_NOTE get() = WorshipChrome.tr("التذكير بيشتغل على تطبيق الأندرويد بعد ما تسمح بالإشعارات.")

    /** "HH:MM" or null. */
    fun parse(time: String?): LocalTime? {
        val raw = time?.trim().orEmpty()
        if (!Regex("^([01]\\d|2[0-3]):[0-5]\\d$").matches(raw)) return null
        val (h, m) = raw.split(":")
        return LocalTime.of(h.toInt(), m.toInt())
    }

    /** The first occurrence at or after now: today if the time has not passed, otherwise tomorrow. */
    fun nextOccurrence(time: String?, now: Instant, zone: ZoneId): Instant? {
        val t = parse(time) ?: return null
        val today = now.atZone(zone).toLocalDate()
        var at = ZonedDateTime.of(today, t, zone)
        // At exactly the reminder's own minute the occurrence counts as passed: the notifier fires on the
        // minute, so an occurrence that is not strictly after now has already happened (KhatmaReminderTest
        // names this case exactlyNowCountsAsPassed).
        if (!at.toInstant().isAfter(now)) at = ZonedDateTime.of(today.plusDays(1), t, zone)
        return at.toInstant()
    }

    /** The date key legacy compares against (en-CA local day), used to decide "today or tomorrow". */
    fun localDay(now: Instant, zone: ZoneId): LocalDate = now.atZone(zone).toLocalDate()
}
