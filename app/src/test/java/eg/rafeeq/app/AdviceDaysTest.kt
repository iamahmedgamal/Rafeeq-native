package eg.rafeeq.app

import eg.rafeeq.app.notif.AdviceDays
import eg.rafeeq.app.notif.AdviceTemplate
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * One assertion per default template on the real weekday it fires.
 *
 * The fasting reminders are meant for the evening BEFORE the fast (Ahmed, 2026-12-05, after the legacy texts were
 * read): fasting_mon says "تذكير بصيام غدٍ الاثنين" and fasting_thu says "تذكير بصيام غدٍ الخميس", so the Monday
 * template fires on Sunday evening and the Thursday one on Wednesday evening. That is the legacy behaviour and it
 * is kept exactly. The Friday templates fire on Friday itself.
 */
class AdviceDaysTest {
    private val cairo = ZoneId.of("Africa/Cairo")
    // Friday 2026-12-04 09:00 Cairo.
    private val now = ZonedDateTime.of(2026, 12, 4, 9, 0, 0, 0, cairo)

    private fun tpl(id: String, weekday: Int, hour: Int, minute: Int) = AdviceTemplate(id, "smartAdhkar", weekday, hour, minute)

    @Test fun legacyNumbersAreTheOnesTheAppShipped() {
        assertEquals(1, AdviceDays.legacyWeekday("fasting_mon"))
        assertEquals(4, AdviceDays.legacyWeekday("fasting_thu"))
        assertEquals(6, AdviceDays.legacyWeekday("friday_kahf"))
        assertEquals(6, AdviceDays.legacyWeekday("friday_salawat"))
        assertEquals(0, AdviceDays.legacyWeekday("adhkar_morning"))
    }

    @Test fun mondayFastReminderFiresSundayEveningForTomorrowsFast() {
        val t = tpl("fasting_mon", 1, 20, 30)
        assertEquals(7, AdviceDays.isoDay(t))
        val n = AdviceDays.nextFire(t, now)
        assertEquals(DayOfWeek.SUNDAY, n.dayOfWeek)
        assertEquals(2026, n.year); assertEquals(12, n.monthValue); assertEquals(6, n.dayOfMonth)
        assertEquals(20, n.hour); assertEquals(30, n.minute)
    }

    @Test fun thursdayFastReminderFiresWednesdayEveningForTomorrowsFast() {
        val t = tpl("fasting_thu", 4, 20, 30)
        assertEquals(3, AdviceDays.isoDay(t))
        val n = AdviceDays.nextFire(t, now)
        assertEquals(DayOfWeek.WEDNESDAY, n.dayOfWeek)
        assertEquals(9, n.dayOfMonth)
        assertEquals(20, n.hour); assertEquals(30, n.minute)
    }

    @Test fun fridayTemplatesFireOnFriday() {
        for (id in listOf("friday_kahf", "friday_salawat")) {
            val t = tpl(id, 6, 9, 30)
            assertEquals("$id day", 5, AdviceDays.isoDay(t))
            val n = AdviceDays.nextFire(t, now)
            assertEquals("$id fires on Friday", DayOfWeek.FRIDAY, n.dayOfWeek)
            assertEquals(4, n.dayOfMonth) // today is Friday, 09:30 is still ahead
        }
    }

    @Test fun dailyTemplates() {
        for (id in listOf("adhkar_morning", "adhkar_evening", "adhkar_sleep", "services_tip", "family_daily_tip")) {
            val t = tpl(id, 0, 12, 0)
            assertEquals("$id every day", 0, AdviceDays.isoDay(t))
            val n = AdviceDays.nextFire(t, now)
            assertEquals("$id today when still ahead", 4, n.dayOfMonth)
        }
    }

    @Test fun hourZeroMeansEightAndPastRollsToTomorrow() {
        val t = tpl("adhkar_morning", 0, 0, 0)
        val n = AdviceDays.nextFire(t, now)
        assertEquals(8, n.hour)
        assertEquals(5, AdviceDays.nextFire(tpl("adhkar_evening", 0, 7, 0), now).dayOfMonth)
    }

    @Test fun unknownTemplateKeepsItsLegacyDay() {
        // 3 in the legacy numbering is Tuesday.
        assertEquals(2, AdviceDays.isoDay(tpl("custom_x", 3, 10, 0)))
        assertEquals(DayOfWeek.TUESDAY, AdviceDays.nextFire(tpl("custom_x", 3, 10, 0), now).dayOfWeek)
    }

    @Test fun repeatAfterFireAlreadyCarriesAnIsoDay() {
        assertEquals(3, AdviceDays.isoDay(tpl("", 3, 20, 30)))
        assertEquals(DayOfWeek.WEDNESDAY, AdviceDays.nextFire(tpl("", 3, 20, 30), now).dayOfWeek)
    }
}
